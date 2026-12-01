package com.smartspend.report.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Datos del informe PDF de un período (mes o año) para todas las cuentas o una concreta.
 * No incluye traspasos entre cuentas ni ajustes de deudas; en gastos compartidos cuenta la parte del usuario.
 *
 * @param month       1-12, o null para el informe anual
 * @param accountId   null = todas las cuentas
 * @param breakdown   semanas del mes (informe mensual) o meses del año (informe anual)
 * @param budgets     estado de los presupuestos (solo informe mensual de todas las cuentas)
 */
public record FinancialReportDto(
    String userName,
    int year,
    Integer month,
    LocalDate dateFrom,
    LocalDate dateTo,
    LocalDateTime generatedAt,
    Long accountId,
    String scopeLabel,
    List<String> accountNames,
    BigDecimal currentBalance,
    /** Efectivo actual de las cuentas del informe (aparte del saldo bancario) */
    BigDecimal currentCash,
    BigDecimal income,
    BigDecimal expenses,
    BigDecimal net,
    Integer savingsRate,
    List<CategoryLine> expenseCategories,
    List<CategoryLine> incomeCategories,
    List<PeriodLine> breakdown,
    List<BudgetLine> budgets,
    List<TransactionLine> topExpenses,
    List<TransactionLine> transactions
) {
    public record CategoryLine(String name, String color, BigDecimal amount, int percentage) {}

    public record PeriodLine(String label, BigDecimal income, BigDecimal expenses, BigDecimal net) {}

    public record BudgetLine(String name, BigDecimal amount, BigDecimal spent, int percentage, String status) {}

    /** amount: en gastos, la parte del usuario (importe efectivo); cash = pagado/cobrado en efectivo */
    public record TransactionLine(LocalDate date, String title, String category, String categoryColor,
                                  String account, String type, BigDecimal amount, boolean cash) {}
}
