package com.smartspend.budget;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

@Service
public class BudgetService {

    static final int WARNING_THRESHOLD = 80;

    private final BudgetRepository budgetRepository;
    private final CategoryRepository categoryRepository;
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;

    public BudgetService(BudgetRepository budgetRepository, CategoryRepository categoryRepository,
                         TransactionRepository transactionRepository, UserRepository userRepository) {
        this.budgetRepository = budgetRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public BudgetOverviewDto getOverview(String userEmail, Integer year, Integer month) {
        User user = getUser(userEmail);
        LocalDate today = LocalDate.now();
        YearMonth period = resolvePeriod(year, month, today);

        Map<Long, BigDecimal> spentByCategory = spentByCategory(user, period);
        BigDecimal totalSpent = spentByCategory.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        BudgetStatusDto total = null;
        List<BudgetStatusDto> categories = new ArrayList<>();
        for (Budget budget : budgetRepository.findByUser_UserId(user.getUserId())) {
            if (budget.isTotal()) {
                total = toStatus(budget, totalSpent);
            } else {
                categories.add(toStatus(budget, spentByCategory.getOrDefault(budget.getCategory().getId(), BigDecimal.ZERO)));
            }
        }
        // Primero los más cerca del límite
        categories.sort(Comparator.comparingInt(BudgetStatusDto::percentage).reversed()
            .thenComparing(BudgetStatusDto::categoryName, String.CASE_INSENSITIVE_ORDER));

        int daysElapsed;
        if (period.isBefore(YearMonth.from(today))) {
            daysElapsed = period.lengthOfMonth();
        } else if (period.isAfter(YearMonth.from(today))) {
            daysElapsed = 0;
        } else {
            daysElapsed = today.getDayOfMonth();
        }

        return new BudgetOverviewDto(
            period.getYear(),
            period.getMonthValue(),
            period.lengthOfMonth(),
            daysElapsed,
            totalSpent,
            total,
            categories
        );
    }

    @Transactional
    public BudgetStatusDto create(String userEmail, BudgetRequestDto request) {
        User user = getUser(userEmail);

        if (request.categoryId() == null) {
            if (budgetRepository.existsByUser_UserIdAndCategoryIsNull(user.getUserId())) {
                throw new IllegalArgumentException("Ya tienes un presupuesto total mensual. Edítalo en lugar de crear otro.");
            }
            Budget saved = budgetRepository.save(Budget.builder().user(user).amount(request.amount()).build());
            return toStatus(saved, currentMonthSpent(user, null));
        }

        Category category = categoryRepository.findById(request.categoryId())
            .orElseThrow(() -> new IllegalArgumentException("La categoría no existe."));

        validateCategory(category, user);

        if (budgetRepository.existsByUser_UserIdAndCategory_Id(user.getUserId(), category.getId())) {
            throw new IllegalArgumentException("Ya tienes un presupuesto para " + category.getName() + ". Edítalo en lugar de crear otro.");
        }

        Budget saved = budgetRepository.save(Budget.builder()
            .user(user)
            .category(category)
            .amount(request.amount())
            .build());

        return toStatus(saved, currentMonthSpent(user, category.getId()));
    }

    @Transactional
    public BudgetStatusDto update(String userEmail, Long budgetId, BudgetRequestDto request) {
        User user = getUser(userEmail);
        Budget budget = budgetRepository.findByIdAndUser_UserId(budgetId, user.getUserId())
            .orElseThrow(() -> new EntityNotFoundException("Presupuesto no encontrado"));

        budget.setAmount(request.amount());
        Budget saved = budgetRepository.save(budget);
        return toStatus(saved, currentMonthSpent(user, saved.isTotal() ? null : saved.getCategory().getId()));
    }

    @Transactional
    public void delete(String userEmail, Long budgetId) {
        User user = getUser(userEmail);
        Budget budget = budgetRepository.findByIdAndUser_UserId(budgetId, user.getUserId())
            .orElseThrow(() -> new EntityNotFoundException("Presupuesto no encontrado"));
        budgetRepository.delete(budget);
    }

    // ---------------------------------------------------------------------

    private void validateCategory(Category category, User user) {
        if (category.getType() != TransactionType.EXPENSE) {
            throw new IllegalArgumentException("Solo se pueden presupuestar categorías de gasto.");
        }
        boolean isDefault = Boolean.TRUE.equals(category.getIsDefault());
        boolean isOwn = category.getUser() != null && category.getUser().getUserId().equals(user.getUserId());
        if (!isDefault && !isOwn) {
            throw new IllegalArgumentException("La categoría no existe.");
        }
        if (com.smartspend.category.InternalCategories.isInternal(category)) {
            throw new IllegalArgumentException("Los traspasos y movimientos de efectivo no se pueden presupuestar.");
        }
    }

    /** Gasto del mes actual de una categoría, o el total del mes si categoryId es null */
    private BigDecimal currentMonthSpent(User user, Long categoryId) {
        Map<Long, BigDecimal> spent = spentByCategory(user, YearMonth.now());
        if (categoryId == null) {
            return spent.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        return spent.getOrDefault(categoryId, BigDecimal.ZERO);
    }

    private Map<Long, BigDecimal> spentByCategory(User user, YearMonth period) {
        Map<Long, BigDecimal> result = new HashMap<>();
        for (Object[] row : transactionRepository.sumExpensesByCategoryForUser(user.getUserId(), period.atDay(1), period.atEndOfMonth())) {
            result.put((Long) row[0], row[1] != null ? (BigDecimal) row[1] : BigDecimal.ZERO);
        }
        return result;
    }

    private BudgetStatusDto toStatus(Budget budget, BigDecimal spent) {
        Category c = budget.getCategory();
        int pct = percentage(spent, budget.getAmount());
        // El estado se decide con importes exactos; el % redondeado es solo para mostrar
        BigDecimal limit = budget.getAmount();
        BigDecimal warningFrom = limit.multiply(BigDecimal.valueOf(WARNING_THRESHOLD)).divide(BigDecimal.valueOf(100));
        String status = spent.compareTo(limit) > 0 ? "EXCEEDED" : spent.compareTo(warningFrom) >= 0 ? "WARNING" : "OK";
        return new BudgetStatusDto(
            budget.getId(),
            c != null ? c.getId() : null,
            c != null ? c.getName() : null,
            c != null ? c.getColor() : null,
            c != null ? c.getIcon() : null,
            budget.getAmount(),
            spent,
            budget.getAmount().subtract(spent),
            pct,
            status
        );
    }

    static int percentage(BigDecimal spent, BigDecimal limit) {
        if (limit == null || limit.signum() <= 0) {
            return 0;
        }
        return spent.multiply(BigDecimal.valueOf(100)).divide(limit, 0, RoundingMode.HALF_UP).intValue();
    }

    private YearMonth resolvePeriod(Integer year, Integer month, LocalDate today) {
        if (year == null || month == null) {
            return YearMonth.from(today);
        }
        if (month < 1 || month > 12 || year < 2000 || year > 2100) {
            throw new IllegalArgumentException("Mes o año no válidos.");
        }
        return YearMonth.of(year, month);
    }

    private User getUser(String email) {
        return userRepository.findByUserEmail(email)
            .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));
    }
}
