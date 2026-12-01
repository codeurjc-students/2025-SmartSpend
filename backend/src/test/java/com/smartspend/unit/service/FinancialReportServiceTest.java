package com.smartspend.unit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import com.smartspend.budget.BudgetService;
import com.smartspend.budget.dtos.BudgetOverviewDto;
import com.smartspend.budget.dtos.BudgetStatusDto;
import com.smartspend.category.Category;
import com.smartspend.report.FinancialReportService;
import com.smartspend.report.dtos.FinancialReportDto;
import com.smartspend.transaction.Transaction;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionType;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

import jakarta.persistence.EntityNotFoundException;

@ExtendWith(MockitoExtension.class)
class FinancialReportServiceTest {

    private static final String EMAIL = "report@example.com";

    @Mock private TransactionRepository transactionRepository;
    @Mock private BankAccountRepository bankAccountRepository;
    @Mock private UserRepository userRepository;
    @Mock private BudgetService budgetService;

    @InjectMocks private FinancialReportService service;

    private User user;
    private BankAccount main;
    private Category food;
    private Category salary;

    @BeforeEach
    void setUp() {
        user = new User("Ana", EMAIL, "x");
        user.setUserId(1L);
        when(userRepository.findByUserEmail(EMAIL)).thenReturn(Optional.of(user));

        main = new BankAccount(user, "Principal", new BigDecimal("1500.00"));
        main.setId(1L);
        food = new Category("Comida", "", "#e74c3c", TransactionType.EXPENSE, "🛒");
        food.setId(10L);
        salary = new Category("Nómina", "", "#27ae60", TransactionType.INCOME, "💰");
        salary.setId(20L);
    }

    private Transaction tx(String title, String amount, String effective, TransactionType type, Category c, LocalDate date) {
        Transaction t = new Transaction();
        t.setTitle(title);
        t.setAmount(new BigDecimal(amount));
        t.setEffectiveAmount(effective != null ? new BigDecimal(effective) : null);
        t.setType(type);
        t.setCategory(c);
        t.setAccount(main);
        t.setDate(date);
        return t;
    }

    @Test
    @DisplayName("Monthly report of all accounts: totals, rate, categories, weeks, budgets and top expenses")
    void monthlyReportAllAccounts() {
        when(bankAccountRepository.findByUser_UserId(1L)).thenReturn(List.of(main));
        when(transactionRepository.findForReport(eq(1L), isNull(), eq(LocalDate.of(2026, 3, 1)), eq(LocalDate.of(2026, 3, 31))))
            .thenReturn(List.of(
                tx("Nómina", "2000.00", null, TransactionType.INCOME, salary, LocalDate.of(2026, 3, 1)),
                tx("Cena compartida", "120.00", "40.00", TransactionType.EXPENSE, food, LocalDate.of(2026, 3, 9)),
                tx("Súper", "160.00", null, TransactionType.EXPENSE, food, LocalDate.of(2026, 3, 30))
            ));
        BudgetStatusDto foodBudget = new BudgetStatusDto(5L, 10L, "Comida", "#e74c3c", "🛒",
            new BigDecimal("250.00"), new BigDecimal("200.00"), new BigDecimal("50.00"), 80, "WARNING");
        when(budgetService.getOverview(EMAIL, 2026, 3))
            .thenReturn(new BudgetOverviewDto(2026, 3, 31, 31, new BigDecimal("200.00"), null, List.of(foodBudget)));

        FinancialReportDto r = service.build(EMAIL, 2026, 3, null);

        assertEquals("Ana", r.userName());
        assertEquals("Todas las cuentas", r.scopeLabel());
        // El gasto compartido cuenta solo la parte del usuario (40)
        assertEquals(0, new BigDecimal("2000.00").compareTo(r.income()));
        assertEquals(0, new BigDecimal("200.00").compareTo(r.expenses()));
        assertEquals(0, new BigDecimal("1800.00").compareTo(r.net()));
        assertEquals(90, r.savingsRate());

        assertEquals(1, r.expenseCategories().size());
        assertEquals(100, r.expenseCategories().get(0).percentage());

        // Semanas: 1-7, 8-14, 15-21, 22-28, 29-31
        assertEquals(5, r.breakdown().size());
        assertEquals("Días 29-31", r.breakdown().get(4).label());
        assertEquals(0, new BigDecimal("160.00").compareTo(r.breakdown().get(4).expenses()));
        assertEquals(0, new BigDecimal("40.00").compareTo(r.breakdown().get(1).expenses()));

        assertEquals(1, r.budgets().size());
        assertEquals("WARNING", r.budgets().get(0).status());

        assertEquals("Súper", r.topExpenses().get(0).title());
        assertEquals(3, r.transactions().size());
        assertEquals(0, new BigDecimal("1500.00").compareTo(r.currentBalance()));
    }

    @Test
    @DisplayName("Yearly report of one account: 12 months, no budgets, ownership checked")
    void yearlyReportSingleAccount() {
        when(bankAccountRepository.findByIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(main));
        when(transactionRepository.findForReport(eq(1L), eq(1L), eq(LocalDate.of(2025, 1, 1)), eq(LocalDate.of(2025, 12, 31))))
            .thenReturn(List.of(tx("Súper", "50.00", null, TransactionType.EXPENSE, food, LocalDate.of(2025, 7, 4))));

        FinancialReportDto r = service.build(EMAIL, 2025, null, 1L);

        assertNull(r.month());
        assertEquals("Principal", r.scopeLabel());
        assertEquals(12, r.breakdown().size());
        assertEquals("jul", r.breakdown().get(6).label());
        assertEquals(0, new BigDecimal("50.00").compareTo(r.breakdown().get(6).expenses()));
        assertTrue(r.budgets().isEmpty());
        assertNull(r.savingsRate());
        verify(budgetService, never()).getOverview(any(), any(), any());
    }

    @Test
    @DisplayName("Account of another user is not found")
    void foreignAccount() {
        when(bankAccountRepository.findByIdAndUser_UserId(99L, 1L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> service.build(EMAIL, 2026, 3, 99L));
        verify(transactionRepository, never()).findForReport(any(), any(), any(), any());
    }

    @Test
    @DisplayName("Invalid month is rejected")
    void invalidMonth() {
        assertThrows(IllegalArgumentException.class, () -> service.build(EMAIL, 2026, 13, null));
    }
}
