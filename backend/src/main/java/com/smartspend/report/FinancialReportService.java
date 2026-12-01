package com.smartspend.report;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartspend.bankAccount.BankAccount;
import com.smartspend.bankAccount.BankAccountRepository;
import com.smartspend.budget.BudgetService;
import com.smartspend.budget.dtos.BudgetOverviewDto;
import com.smartspend.budget.dtos.BudgetStatusDto;
import com.smartspend.category.Category;
import com.smartspend.report.dtos.FinancialReportDto;
import com.smartspend.report.dtos.FinancialReportDto.BudgetLine;
import com.smartspend.report.dtos.FinancialReportDto.CategoryLine;
import com.smartspend.report.dtos.FinancialReportDto.PeriodLine;
import com.smartspend.report.dtos.FinancialReportDto.TransactionLine;
import com.smartspend.transaction.Transaction;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionType;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

import jakarta.persistence.EntityNotFoundException;

/** Calcula el contenido del informe PDF (mensual o anual, todas las cuentas o una) */
@Service
public class FinancialReportService {

    private static final Locale ES = Locale.of("es", "ES");
    private static final int TOP_EXPENSES = 5;

    private final TransactionRepository transactionRepository;
    private final BankAccountRepository bankAccountRepository;
    private final UserRepository userRepository;
    private final BudgetService budgetService;

    public FinancialReportService(TransactionRepository transactionRepository, BankAccountRepository bankAccountRepository,
                                  UserRepository userRepository, BudgetService budgetService) {
        this.transactionRepository = transactionRepository;
        this.bankAccountRepository = bankAccountRepository;
        this.userRepository = userRepository;
        this.budgetService = budgetService;
    }

    @Transactional(readOnly = true)
    public FinancialReportDto build(String userEmail, int year, Integer month, Long accountId) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));

        if (year < 2000 || year > 2100 || (month != null && (month < 1 || month > 12))) {
            throw new IllegalArgumentException("Mes o año no válidos.");
        }

        List<BankAccount> accounts;
        if (accountId != null) {
            BankAccount account = bankAccountRepository.findByIdAndUser_UserId(accountId, user.getUserId())
                .orElseThrow(() -> new EntityNotFoundException("Cuenta no encontrada"));
            accounts = List.of(account);
        } else {
            accounts = new ArrayList<>(bankAccountRepository.findByUser_UserId(user.getUserId()));
            accounts.sort(Comparator.comparing(BankAccount::getId));
        }

        LocalDate from = month != null ? YearMonth.of(year, month).atDay(1) : LocalDate.of(year, 1, 1);
        LocalDate to = month != null ? YearMonth.of(year, month).atEndOfMonth() : LocalDate.of(year, 12, 31);

        List<Transaction> txs = transactionRepository.findForReport(user.getUserId(), accountId, from, to);

        BigDecimal income = BigDecimal.ZERO;
        BigDecimal expenses = BigDecimal.ZERO;
        Map<Long, BigDecimal> expenseByCat = new LinkedHashMap<>();
        Map<Long, BigDecimal> incomeByCat = new LinkedHashMap<>();
        Map<Long, Category> categories = new LinkedHashMap<>();
        List<TransactionLine> lines = new ArrayList<>();

        for (Transaction t : txs) {
            BigDecimal amount = amountOf(t);
            Category c = t.getCategory();
            categories.putIfAbsent(c.getId(), c);
            if (t.getType() == TransactionType.INCOME) {
                income = income.add(amount);
                incomeByCat.merge(c.getId(), amount, BigDecimal::add);
            } else {
                expenses = expenses.add(amount);
                expenseByCat.merge(c.getId(), amount, BigDecimal::add);
            }
            lines.add(new TransactionLine(t.getDate(), t.getTitle(), c.getName(), c.getColor(),
                t.getAccount().getAccountName(), t.getType().name(), amount, t.isCash()));
        }

        BigDecimal net = income.subtract(expenses);
        Integer savingsRate = income.signum() > 0
            ? net.multiply(BigDecimal.valueOf(100)).divide(income, 0, RoundingMode.HALF_UP).intValue()
            : null;

        List<TransactionLine> topExpenses = lines.stream()
            .filter(l -> TransactionType.EXPENSE.name().equals(l.type()))
            .sorted(Comparator.comparing(TransactionLine::amount).reversed())
            .limit(TOP_EXPENSES)
            .toList();

        List<BudgetLine> budgets = List.of();
        if (month != null && accountId == null) {
            BudgetOverviewDto overview = budgetService.getOverview(userEmail, year, month);
            List<BudgetLine> b = new ArrayList<>();
            if (overview.total() != null) {
                b.add(toBudgetLine(overview.total()));
            }
            overview.categories().forEach(s -> b.add(toBudgetLine(s)));
            budgets = b;
        }

        BigDecimal currentBalance = accounts.stream()
            .map(a -> a.getCurrentBalance() != null ? a.getCurrentBalance() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal currentCash = accounts.stream()
            .map(a -> a.getCashBalance() != null ? a.getCashBalance() : BigDecimal.ZERO)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new FinancialReportDto(
            user.getUserName(),
            year,
            month,
            from,
            to,
            LocalDateTime.now(),
            accountId,
            accountId != null ? accounts.get(0).getAccountName() : "Todas las cuentas",
            accounts.stream().map(BankAccount::getAccountName).toList(),
            currentBalance,
            currentCash,
            income,
            expenses,
            net,
            savingsRate,
            categoryLines(expenseByCat, categories, expenses),
            categoryLines(incomeByCat, categories, income),
            month != null ? weeklyBreakdown(txs, from, to) : monthlyBreakdown(txs, year),
            budgets,
            topExpenses,
            lines
        );
    }

    private static BigDecimal amountOf(Transaction t) {
        if (t.getType() == TransactionType.EXPENSE && t.getEffectiveAmount() != null) {
            return t.getEffectiveAmount();
        }
        return t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO;
    }

    private static List<CategoryLine> categoryLines(Map<Long, BigDecimal> totals, Map<Long, Category> categories, BigDecimal grandTotal) {
        return totals.entrySet().stream()
            .sorted(Map.Entry.<Long, BigDecimal>comparingByValue().reversed())
            .map(e -> {
                Category c = categories.get(e.getKey());
                return new CategoryLine(c.getName(), c.getColor(), e.getValue(), percentage(e.getValue(), grandTotal));
            })
            .toList();
    }

    /** Semanas naturales del mes por días: 1-7, 8-14, 15-21, 22-28, 29-fin */
    private static List<PeriodLine> weeklyBreakdown(List<Transaction> txs, LocalDate from, LocalDate to) {
        List<PeriodLine> result = new ArrayList<>();
        for (int start = 1; start <= to.getDayOfMonth(); start += 7) {
            int end = Math.min(start + 6, to.getDayOfMonth());
            final int s = start;
            final int e = end;
            List<Transaction> slice = txs.stream()
                .filter(t -> t.getDate().getDayOfMonth() >= s && t.getDate().getDayOfMonth() <= e)
                .toList();
            result.add(periodLine("Días " + s + "-" + e, slice));
        }
        return result;
    }

    private static List<PeriodLine> monthlyBreakdown(List<Transaction> txs, int year) {
        List<PeriodLine> result = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            final int month = m;
            List<Transaction> slice = txs.stream().filter(t -> t.getDate().getMonthValue() == month).toList();
            String label = YearMonth.of(year, m).getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
            result.add(periodLine(label, slice));
        }
        return result;
    }

    private static PeriodLine periodLine(String label, List<Transaction> slice) {
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        for (Transaction t : slice) {
            if (t.getType() == TransactionType.INCOME) {
                in = in.add(amountOf(t));
            } else {
                out = out.add(amountOf(t));
            }
        }
        return new PeriodLine(label, in, out, in.subtract(out));
    }

    private static BudgetLine toBudgetLine(BudgetStatusDto s) {
        return new BudgetLine(s.categoryName() != null ? s.categoryName() : "Total del mes",
            s.amount(), s.spent(), s.percentage(), s.status());
    }

    private static int percentage(BigDecimal part, BigDecimal total) {
        if (total == null || total.signum() <= 0) {
            return 0;
        }
        return part.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValue();
    }
}
