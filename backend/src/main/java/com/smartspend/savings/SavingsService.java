package com.smartspend.savings;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartspend.savings.dtos.SavingsMonthDto;
import com.smartspend.savings.dtos.SavingsOverviewDto;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionType;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

import jakarta.persistence.EntityNotFoundException;

/**
 * Ahorro = ingresos - gastos del mes, en todas las cuentas del usuario.
 * Los traspasos entre cuentas y los ajustes de deudas no cuentan (excludeFromStats).
 */
@Service
public class SavingsService {

    static final int HISTORY_MONTHS = 6;

    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;

    public SavingsService(TransactionRepository transactionRepository, UserRepository userRepository) {
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public SavingsOverviewDto getOverview(String userEmail, Integer year, Integer month) {
        User user = getUser(userEmail);
        YearMonth period = resolvePeriod(year, month);

        List<SavingsMonthDto> history = new ArrayList<>();
        for (int i = HISTORY_MONTHS - 1; i >= 0; i--) {
            history.add(monthTotals(user, period.minusMonths(i)));
        }
        SavingsMonthDto current = history.get(history.size() - 1);
        BigDecimal accumulated = history.stream().map(SavingsMonthDto::savings).reduce(BigDecimal.ZERO, BigDecimal::add);

        Integer rate = current.income().signum() > 0
            ? current.savings().multiply(BigDecimal.valueOf(100)).divide(current.income(), 0, RoundingMode.HALF_UP).intValue()
            : null;

        BigDecimal goal = user.getMonthlySavingsGoal();
        int goalPercentage = 0;
        if (goal != null && goal.signum() > 0 && current.savings().signum() > 0) {
            goalPercentage = current.savings().multiply(BigDecimal.valueOf(100)).divide(goal, 0, RoundingMode.HALF_UP).intValue();
        }

        return new SavingsOverviewDto(
            period.getYear(),
            period.getMonthValue(),
            current.income(),
            current.expenses(),
            current.savings(),
            rate,
            goal,
            goalPercentage,
            history,
            accumulated
        );
    }

    @Transactional
    public BigDecimal setGoal(String userEmail, BigDecimal amount) {
        User user = getUser(userEmail);
        user.setMonthlySavingsGoal(amount);
        userRepository.save(user);
        return amount;
    }

    @Transactional
    public void removeGoal(String userEmail) {
        User user = getUser(userEmail);
        user.setMonthlySavingsGoal(null);
        userRepository.save(user);
    }

    private SavingsMonthDto monthTotals(User user, YearMonth ym) {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expenses = BigDecimal.ZERO;
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();
        for (Object[] row : transactionRepository.sumByTypeForUser(user.getUserId(), from, to)) {
            BigDecimal value = row[1] != null ? (BigDecimal) row[1] : BigDecimal.ZERO;
            if (row[0] == TransactionType.INCOME) {
                income = income.add(value);
            } else if (row[0] == TransactionType.EXPENSE) {
                expenses = expenses.add(value);
            }
        }
        return new SavingsMonthDto(ym.getYear(), ym.getMonthValue(), income, expenses, income.subtract(expenses));
    }

    private YearMonth resolvePeriod(Integer year, Integer month) {
        if (year == null || month == null) {
            return YearMonth.now();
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
