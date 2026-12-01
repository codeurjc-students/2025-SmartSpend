package com.smartspend.unit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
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

import com.smartspend.budget.Budget;
import com.smartspend.budget.BudgetRepository;
import com.smartspend.budget.BudgetService;
import com.smartspend.budget.dtos.BudgetOverviewDto;
import com.smartspend.budget.dtos.BudgetRequestDto;
import com.smartspend.budget.dtos.BudgetStatusDto;
import com.smartspend.category.Category;
import com.smartspend.category.CategoryRepository;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionType;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

import jakarta.persistence.EntityNotFoundException;

@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    private static final String EMAIL = "budget@example.com";

    @Mock private BudgetRepository budgetRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private BudgetService budgetService;

    private User user;
    private Category food;
    private Category leisure;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setUserId(1L);
        user.setUserEmail(EMAIL);

        food = new Category("Comida", "", "#e74c3c", TransactionType.EXPENSE, "🛒");
        food.setId(10L);
        leisure = new Category("Ocio", "", "#34495e", TransactionType.EXPENSE, "🎬");
        leisure.setId(11L);

        when(userRepository.findByUserEmail(EMAIL)).thenReturn(Optional.of(user));
    }

    private Budget budget(Long id, Category category, String amount) {
        return Budget.builder().id(id).user(user).category(category).amount(new BigDecimal(amount)).build();
    }

    private List<Object[]> spent(Object[]... rows) {
        List<Object[]> list = new ArrayList<>();
        for (Object[] row : rows) list.add(row);
        return list;
    }

    @Test
    @DisplayName("Overview computes spent, remaining, percentage and status per category and for the total")
    void overviewComputesStatuses() {
        when(budgetRepository.findByUser_UserId(1L)).thenReturn(List.of(
            budget(1L, food, "200.00"),
            budget(2L, leisure, "100.00"),
            budget(3L, null, "500.00")
        ));
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(spent(
            new Object[]{10L, new BigDecimal("150.00")},   // Comida 75 %
            new Object[]{11L, new BigDecimal("120.00")},   // Ocio 120 %
            new Object[]{99L, new BigDecimal("80.00")}     // categoría sin presupuesto: cuenta para el total
        ));

        BudgetOverviewDto overview = budgetService.getOverview(EMAIL, 2026, 3);

        assertEquals(2026, overview.year());
        assertEquals(3, overview.month());
        assertEquals(31, overview.daysInMonth());
        assertEquals(0, new BigDecimal("350.00").compareTo(overview.totalSpent()));

        BudgetStatusDto total = overview.total();
        assertEquals(70, total.percentage());
        assertEquals("OK", total.status());
        assertNull(total.categoryId());

        // Ordenadas por porcentaje descendente
        BudgetStatusDto first = overview.categories().get(0);
        assertEquals("Ocio", first.categoryName());
        assertEquals(120, first.percentage());
        assertEquals("EXCEEDED", first.status());
        assertEquals(0, new BigDecimal("-20.00").compareTo(first.remaining()));

        BudgetStatusDto second = overview.categories().get(1);
        assertEquals("Comida", second.categoryName());
        assertEquals(75, second.percentage());
        assertEquals("OK", second.status());
    }

    @Test
    @DisplayName("80 % or more is WARNING; exactly 100 % is still WARNING, above is EXCEEDED")
    void warningThresholds() {
        when(budgetRepository.findByUser_UserId(1L)).thenReturn(List.of(
            budget(1L, food, "100.00"),
            budget(2L, leisure, "100.00")
        ));
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(spent(
            new Object[]{10L, new BigDecimal("80.00")},
            new Object[]{11L, new BigDecimal("100.00")}
        ));

        List<BudgetStatusDto> categories = budgetService.getOverview(EMAIL, 2026, 3).categories();

        assertEquals(List.of("WARNING", "WARNING"), categories.stream().map(BudgetStatusDto::status).toList());
    }

    @Test
    @DisplayName("Spent amounts are queried for the whole requested month across all user accounts")
    void overviewQueriesWholeMonthForUser() {
        when(budgetRepository.findByUser_UserId(1L)).thenReturn(List.of());
        when(transactionRepository.sumExpensesByCategoryForUser(anyLong(), any(), any())).thenReturn(List.of());

        budgetService.getOverview(EMAIL, 2024, 2);

        verify(transactionRepository).sumExpensesByCategoryForUser(1L, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29));
    }

    @Test
    @DisplayName("Past month counts all days as elapsed; current month uses today")
    void daysElapsed() {
        when(budgetRepository.findByUser_UserId(1L)).thenReturn(List.of());
        when(transactionRepository.sumExpensesByCategoryForUser(anyLong(), any(), any())).thenReturn(List.of());

        assertEquals(31, budgetService.getOverview(EMAIL, 2020, 1).daysElapsed());

        YearMonth now = YearMonth.now();
        assertEquals(LocalDate.now().getDayOfMonth(),
            budgetService.getOverview(EMAIL, now.getYear(), now.getMonthValue()).daysElapsed());
    }

    @Test
    @DisplayName("Invalid month is rejected")
    void invalidMonth() {
        assertThrows(IllegalArgumentException.class, () -> budgetService.getOverview(EMAIL, 2026, 13));
    }

    @Test
    @DisplayName("Creates a category budget for a default expense category")
    void createCategoryBudget() {
        food.setIsDefault(true);
        when(categoryRepository.findById(10L)).thenReturn(Optional.of(food));
        when(budgetRepository.existsByUser_UserIdAndCategory_Id(1L, 10L)).thenReturn(false);
        when(budgetRepository.save(any(Budget.class))).thenAnswer(inv -> {
            Budget b = inv.getArgument(0);
            b.setId(5L);
            return b;
        });
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any()))
            .thenReturn(spent(new Object[]{10L, new BigDecimal("50.00")}));

        BudgetStatusDto created = budgetService.create(EMAIL, new BudgetRequestDto(10L, new BigDecimal("200.00")));

        assertEquals(5L, created.id());
        assertEquals("Comida", created.categoryName());
        assertEquals(25, created.percentage());
    }

    @Test
    @DisplayName("Creates the total monthly budget when categoryId is null")
    void createTotalBudget() {
        when(budgetRepository.existsByUser_UserIdAndCategoryIsNull(1L)).thenReturn(false);
        when(budgetRepository.save(any(Budget.class))).thenAnswer(inv -> inv.getArgument(0));
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(spent(
            new Object[]{10L, new BigDecimal("100.00")},
            new Object[]{11L, new BigDecimal("50.00")}
        ));

        BudgetStatusDto created = budgetService.create(EMAIL, new BudgetRequestDto(null, new BigDecimal("1000.00")));

        assertNull(created.categoryId());
        assertEquals(0, new BigDecimal("150.00").compareTo(created.spent()));
        assertEquals(15, created.percentage());
    }

    @Test
    @DisplayName("Rejects a second total budget")
    void rejectDuplicateTotal() {
        when(budgetRepository.existsByUser_UserIdAndCategoryIsNull(1L)).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
            () -> budgetService.create(EMAIL, new BudgetRequestDto(null, new BigDecimal("1000.00"))));
        verify(budgetRepository, never()).save(any());
    }

    @Test
    @DisplayName("Rejects a duplicate budget for the same category")
    void rejectDuplicateCategory() {
        food.setIsDefault(true);
        when(categoryRepository.findById(10L)).thenReturn(Optional.of(food));
        when(budgetRepository.existsByUser_UserIdAndCategory_Id(1L, 10L)).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
            () -> budgetService.create(EMAIL, new BudgetRequestDto(10L, new BigDecimal("50.00"))));
        verify(budgetRepository, never()).save(any());
    }

    @Test
    @DisplayName("Rejects income categories, internal transfer categories and other users' categories")
    void rejectInvalidCategories() {
        Category salary = new Category("Nómina", "", "#27ae60", TransactionType.INCOME, "💰");
        salary.setId(20L);
        Category transfer = new Category("Traspaso (Salida)", "", "#6c757d", TransactionType.EXPENSE, "⇄");
        transfer.setId(21L);
        User other = new User();
        other.setUserId(2L);
        Category foreign = new Category("Privada", "", "#000000", TransactionType.EXPENSE, other, "🔒");
        foreign.setId(22L);

        when(categoryRepository.findById(20L)).thenReturn(Optional.of(salary));
        when(categoryRepository.findById(21L)).thenReturn(Optional.of(transfer));
        when(categoryRepository.findById(22L)).thenReturn(Optional.of(foreign));

        for (Long id : List.of(20L, 21L, 22L)) {
            assertThrows(IllegalArgumentException.class,
                () -> budgetService.create(EMAIL, new BudgetRequestDto(id, new BigDecimal("50.00"))));
        }
        verify(budgetRepository, never()).save(any());
    }

    @Test
    @DisplayName("Updates only the amount of the user's own budget")
    void updateBudget() {
        Budget existing = budget(1L, food, "100.00");
        when(budgetRepository.findByIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(existing));
        when(budgetRepository.save(existing)).thenReturn(existing);
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(List.of());

        BudgetStatusDto updated = budgetService.update(EMAIL, 1L, new BudgetRequestDto(99L, new BigDecimal("300.00")));

        assertEquals(0, new BigDecimal("300.00").compareTo(updated.amount()));
        assertEquals("Comida", updated.categoryName()); // la categoría no cambia aunque se envíe otra
    }

    @Test
    @DisplayName("Update and delete of a budget from another user return not found")
    void foreignBudgetNotFound() {
        when(budgetRepository.findByIdAndUser_UserId(7L, 1L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
            () -> budgetService.update(EMAIL, 7L, new BudgetRequestDto(null, new BigDecimal("10.00"))));
        assertThrows(EntityNotFoundException.class, () -> budgetService.delete(EMAIL, 7L));
        verify(budgetRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Deletes the user's own budget")
    void deleteBudget() {
        Budget existing = budget(1L, food, "100.00");
        when(budgetRepository.findByIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(existing));

        budgetService.delete(EMAIL, 1L);

        verify(budgetRepository).delete(existing);
    }

    @Test
    @DisplayName("Status uses exact amounts: 79.99 % is OK and 100.01 % is EXCEEDED despite rounding")
    void exactThresholds() {
        Category c1 = new Category("A", "", "#000000", TransactionType.EXPENSE, "a"); c1.setId(31L);
        Category c2 = new Category("B", "", "#000000", TransactionType.EXPENSE, "b"); c2.setId(32L);
        when(budgetRepository.findByUser_UserId(1L)).thenReturn(List.of(budget(1L, c1, "100.00"), budget(2L, c2, "100.00")));
        when(transactionRepository.sumExpensesByCategoryForUser(eq(1L), any(), any())).thenReturn(spent(
            new Object[]{31L, new BigDecimal("79.99")},
            new Object[]{32L, new BigDecimal("100.01")}
        ));

        List<BudgetStatusDto> list = budgetService.getOverview(EMAIL, 2026, 3).categories();
        BudgetStatusDto a = list.stream().filter(b -> b.categoryId() == 31L).findFirst().orElseThrow();
        BudgetStatusDto b = list.stream().filter(x -> x.categoryId() == 32L).findFirst().orElseThrow();

        assertEquals("OK", a.status());
        assertEquals("EXCEEDED", b.status());
    }
}
