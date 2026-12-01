package com.smartspend.unit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.smartspend.savings.SavingsService;
import com.smartspend.savings.dtos.SavingsMonthDto;
import com.smartspend.savings.dtos.SavingsOverviewDto;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionType;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class SavingsServiceTest {

    private static final String EMAIL = "saver@example.com";

    @Mock private TransactionRepository transactionRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private SavingsService savingsService;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setUserId(1L);
        user.setUserEmail(EMAIL);
        when(userRepository.findByUserEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private List<Object[]> totals(String income, String expenses) {
        List<Object[]> rows = new ArrayList<>();
        if (income != null) rows.add(new Object[]{TransactionType.INCOME, new BigDecimal(income)});
        if (expenses != null) rows.add(new Object[]{TransactionType.EXPENSE, new BigDecimal(expenses)});
        return rows;
    }

    private void monthReturns(int year, int month, String income, String expenses) {
        LocalDate from = LocalDate.of(year, month, 1);
        when(transactionRepository.sumByTypeForUser(eq(1L), eq(from), eq(from.withDayOfMonth(from.lengthOfMonth()))))
            .thenReturn(totals(income, expenses));
    }

    @Test
    @DisplayName("Savings = income - expenses, with savings rate and goal progress")
    void computesSavingsRateAndGoal() {
        user.setMonthlySavingsGoal(new BigDecimal("400.00"));
        when(transactionRepository.sumByTypeForUser(eq(1L), any(), any())).thenReturn(List.of());
        monthReturns(2026, 6, "2000.00", "1700.00");

        SavingsOverviewDto overview = savingsService.getOverview(EMAIL, 2026, 6);

        assertEquals(0, new BigDecimal("2000.00").compareTo(overview.income()));
        assertEquals(0, new BigDecimal("1700.00").compareTo(overview.expenses()));
        assertEquals(0, new BigDecimal("300.00").compareTo(overview.savings()));
        assertEquals(15, overview.savingsRate());
        assertEquals(75, overview.goalPercentage());
        assertEquals(0, new BigDecimal("400.00").compareTo(overview.goal()));
    }

    @Test
    @DisplayName("History has 6 months ending in the requested month, oldest first, and an accumulated total")
    void historyAndAccumulated() {
        when(transactionRepository.sumByTypeForUser(eq(1L), any(), any())).thenReturn(List.of());
        monthReturns(2026, 1, "1000.00", "1200.00");   // -200
        monthReturns(2026, 2, "1000.00", "800.00");    // +200
        monthReturns(2026, 3, "1500.00", "1000.00");   // +500

        SavingsOverviewDto overview = savingsService.getOverview(EMAIL, 2026, 3);
        List<SavingsMonthDto> history = overview.history();

        assertEquals(6, history.size());
        assertEquals(10, history.get(0).month());
        assertEquals(2025, history.get(0).year());
        assertEquals(3, history.get(5).month());
        assertEquals(0, new BigDecimal("-200.00").compareTo(history.get(3).savings()));
        assertEquals(0, new BigDecimal("500.00").compareTo(overview.accumulated()));
        verify(transactionRepository, times(6)).sumByTypeForUser(eq(1L), any(), any());
    }

    @Test
    @DisplayName("Without income the rate is null; negative savings give 0 % goal progress")
    void noIncomeAndNegativeSavings() {
        user.setMonthlySavingsGoal(new BigDecimal("100.00"));
        when(transactionRepository.sumByTypeForUser(eq(1L), any(), any())).thenReturn(List.of());
        monthReturns(2026, 6, null, "50.00");

        SavingsOverviewDto overview = savingsService.getOverview(EMAIL, 2026, 6);

        assertNull(overview.savingsRate());
        assertEquals(0, new BigDecimal("-50.00").compareTo(overview.savings()));
        assertEquals(0, overview.goalPercentage());
    }

    @Test
    @DisplayName("Without goal the goal is null and progress 0")
    void noGoal() {
        when(transactionRepository.sumByTypeForUser(eq(1L), any(), any())).thenReturn(List.of());
        monthReturns(2026, 6, "1000.00", "500.00");

        SavingsOverviewDto overview = savingsService.getOverview(EMAIL, 2026, 6);

        assertNull(overview.goal());
        assertEquals(0, overview.goalPercentage());
        assertEquals(50, overview.savingsRate());
    }

    @Test
    @DisplayName("Invalid month is rejected")
    void invalidMonth() {
        assertThrows(IllegalArgumentException.class, () -> savingsService.getOverview(EMAIL, 2026, 0));
    }

    @Test
    @DisplayName("Sets and removes the monthly savings goal")
    void setAndRemoveGoal() {
        savingsService.setGoal(EMAIL, new BigDecimal("250.00"));
        assertEquals(0, new BigDecimal("250.00").compareTo(user.getMonthlySavingsGoal()));

        savingsService.removeGoal(EMAIL);
        assertNull(user.getMonthlySavingsGoal());
        verify(userRepository, times(2)).save(user);
    }
}
