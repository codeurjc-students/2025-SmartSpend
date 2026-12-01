package com.smartspend.unit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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

import com.smartspend.bankAccount.BankAccount;
import com.smartspend.bankAccount.BankAccountRepository;
import com.smartspend.category.Category;
import com.smartspend.category.CategoryRepository;
import com.smartspend.charts.GlobalOverviewService;
import com.smartspend.charts.dtos.GlobalOverviewDto;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionType;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

@ExtendWith(MockitoExtension.class)
class GlobalOverviewServiceTest {

    private static final String EMAIL = "global@example.com";

    @Mock private BankAccountRepository bankAccountRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private GlobalOverviewService service;

    private User user;
    private BankAccount main;
    private BankAccount savings;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setUserId(1L);
        user.setUserEmail(EMAIL);
        when(userRepository.findByUserEmail(EMAIL)).thenReturn(Optional.of(user));

        main = new BankAccount(user, "Principal", new BigDecimal("3000.00"));
        main.setId(1L);
        savings = new BankAccount(user, "Ahorros", new BigDecimal("1000.00"));
        savings.setId(2L);
    }

    private void accountTotals(Long accountId, String income, String expenses) {
        when(transactionRepository.findTotalByAccountAndDateRangeAndType(eq(accountId), any(), any(), eq(TransactionType.INCOME)))
            .thenReturn(income == null ? null : new BigDecimal(income));
        when(transactionRepository.findTotalByAccountAndDateRangeAndType(eq(accountId), any(), any(), eq(TransactionType.EXPENSE)))
            .thenReturn(expenses == null ? null : new BigDecimal(expenses));
    }

    @Test
    @DisplayName("Adds up balances, income and expenses of every account and computes each account's share")
    void sumsAllAccounts() {
        when(bankAccountRepository.findByUser_UserId(1L)).thenReturn(List.of(savings, main));
        accountTotals(1L, "2000.00", "750.00");
        accountTotals(2L, "500.00", "250.00");
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(List.of());

        GlobalOverviewDto dto = service.getOverview(EMAIL, 2026, 6);

        assertEquals(0, new BigDecimal("4000.00").compareTo(dto.totalBalance()));
        assertEquals(0, new BigDecimal("2500.00").compareTo(dto.income()));
        assertEquals(0, new BigDecimal("1000.00").compareTo(dto.expenses()));
        assertEquals(0, new BigDecimal("1500.00").compareTo(dto.net()));

        // Ordenadas por id aunque el repositorio las devuelva en otro orden
        assertEquals("Principal", dto.accounts().get(0).name());
        assertEquals(75, dto.accounts().get(0).expenseShare());
        assertEquals(25, dto.accounts().get(1).expenseShare());
        assertEquals(0, new BigDecimal("250.00").compareTo(dto.accounts().get(1).net()));
    }

    @Test
    @DisplayName("Top categories are sorted by amount with their share of total expenses")
    void topCategories() {
        when(bankAccountRepository.findByUser_UserId(1L)).thenReturn(List.of(main));
        accountTotals(1L, "1000.00", "400.00");

        Category food = new Category("Comida", "", "#e74c3c", TransactionType.EXPENSE, "🛒");
        food.setId(10L);
        Category home = new Category("Vivienda", "", "#9b59b6", TransactionType.EXPENSE, "🏠");
        home.setId(11L);
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{10L, new BigDecimal("100.00")});
        rows.add(new Object[]{11L, new BigDecimal("300.00")});
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(rows);
        when(categoryRepository.findAllById(any())).thenReturn(List.of(food, home));

        GlobalOverviewDto dto = service.getOverview(EMAIL, 2026, 6);

        assertEquals("Vivienda", dto.topCategories().get(0).name());
        assertEquals(75, dto.topCategories().get(0).percentage());
        assertEquals("Comida", dto.topCategories().get(1).name());
        assertEquals(25, dto.topCategories().get(1).percentage());
    }

    @Test
    @DisplayName("Monthly period queries the whole month; without month it queries the whole year")
    void periodRanges() {
        when(bankAccountRepository.findByUser_UserId(1L)).thenReturn(List.of());
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(List.of());

        service.getOverview(EMAIL, 2024, 2);
        verify(transactionRepository).sumExpensesByCategoryForUser(1L, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29));

        GlobalOverviewDto yearly = service.getOverview(EMAIL, 2025, null);
        verify(transactionRepository).sumExpensesByCategoryForUser(1L, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31));
        assertNull(yearly.month());
    }

    @Test
    @DisplayName("No accounts or no expenses gives zeros without dividing by zero")
    void emptyUser() {
        when(bankAccountRepository.findByUser_UserId(1L)).thenReturn(List.of(main));
        accountTotals(1L, null, null);
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(List.of());

        GlobalOverviewDto dto = service.getOverview(EMAIL, 2026, 6);

        assertEquals(0, BigDecimal.ZERO.compareTo(dto.expenses()));
        assertEquals(0, dto.accounts().get(0).expenseShare());
        assertTrue(dto.topCategories().isEmpty());
    }

    @Test
    @DisplayName("Invalid month is rejected")
    void invalidMonth() {
        assertThrows(IllegalArgumentException.class, () -> service.getOverview(EMAIL, 2026, 13));
    }
}
