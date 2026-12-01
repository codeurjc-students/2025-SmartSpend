package com.smartspend.charts;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartspend.bankAccount.BankAccount;
import com.smartspend.bankAccount.BankAccountRepository;
import com.smartspend.category.Category;
import com.smartspend.category.CategoryRepository;
import com.smartspend.charts.dtos.GlobalOverviewDto;
import com.smartspend.charts.dtos.GlobalOverviewDto.AccountSummary;
import com.smartspend.charts.dtos.GlobalOverviewDto.CategorySummary;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionType;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

import jakarta.persistence.EntityNotFoundException;

/** Resumen de todas las cuentas del usuario para el apartado "Visión global" de Gráficos */
@Service
public class GlobalOverviewService {

    private final BankAccountRepository bankAccountRepository;
    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;

    public GlobalOverviewService(BankAccountRepository bankAccountRepository, TransactionRepository transactionRepository,
                                 CategoryRepository categoryRepository, UserRepository userRepository) {
        this.bankAccountRepository = bankAccountRepository;
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public GlobalOverviewDto getOverview(String userEmail, int year, Integer month) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));

        if (year < 2000 || year > 2100 || (month != null && (month < 1 || month > 12))) {
            throw new IllegalArgumentException("Mes o año no válidos.");
        }
        LocalDate from = month != null ? YearMonth.of(year, month).atDay(1) : LocalDate.of(year, 1, 1);
        LocalDate to = month != null ? YearMonth.of(year, month).atEndOfMonth() : LocalDate.of(year, 12, 31);

        List<BankAccount> accounts = new ArrayList<>(bankAccountRepository.findByUser_UserId(user.getUserId()));
        accounts.sort(Comparator.comparing(BankAccount::getId));

        BigDecimal totalBalance = BigDecimal.ZERO;
        BigDecimal totalCash = BigDecimal.ZERO;
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpenses = BigDecimal.ZERO;
        List<BigDecimal[]> perAccount = new ArrayList<>();
        for (BankAccount account : accounts) {
            BigDecimal income = nz(transactionRepository.findTotalByAccountAndDateRangeAndType(account.getId(), from, to, TransactionType.INCOME));
            BigDecimal expenses = nz(transactionRepository.findTotalByAccountAndDateRangeAndType(account.getId(), from, to, TransactionType.EXPENSE));
            perAccount.add(new BigDecimal[]{income, expenses});
            totalBalance = totalBalance.add(nz(account.getCurrentBalance()));
            totalCash = totalCash.add(nz(account.getCashBalance()));
            totalIncome = totalIncome.add(income);
            totalExpenses = totalExpenses.add(expenses);
        }

        List<AccountSummary> accountSummaries = new ArrayList<>();
        for (int i = 0; i < accounts.size(); i++) {
            BankAccount a = accounts.get(i);
            BigDecimal income = perAccount.get(i)[0];
            BigDecimal expenses = perAccount.get(i)[1];
            accountSummaries.add(new AccountSummary(
                a.getId(), a.getAccountName(), nz(a.getCurrentBalance()), nz(a.getCashBalance()),
                income, expenses, income.subtract(expenses), percentage(expenses, totalExpenses)));
        }

        List<Object[]> rows = transactionRepository.sumExpensesByCategoryForUser(user.getUserId(), from, to);
        Map<Long, Category> categories = categoryRepository.findAllById(
                rows.stream().map(r -> (Long) r[0]).toList())
            .stream().collect(Collectors.toMap(Category::getId, Function.identity()));

        final BigDecimal expensesForShare = totalExpenses;
        List<CategorySummary> topCategories = rows.stream()
            .filter(r -> categories.containsKey((Long) r[0]))
            .map(r -> {
                Category c = categories.get((Long) r[0]);
                BigDecimal amount = nz((BigDecimal) r[1]);
                return new CategorySummary(c.getId(), c.getName(), c.getColor(), c.getIcon(), amount, percentage(amount, expensesForShare));
            })
            .sorted(Comparator.comparing(CategorySummary::amount).reversed())
            .toList();

        return new GlobalOverviewDto(year, month, totalBalance, totalCash, totalIncome, totalExpenses,
            totalIncome.subtract(totalExpenses), accountSummaries, topCategories);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private static int percentage(BigDecimal part, BigDecimal total) {
        if (total == null || total.signum() <= 0) {
            return 0;
        }
        return part.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValue();
    }
}
