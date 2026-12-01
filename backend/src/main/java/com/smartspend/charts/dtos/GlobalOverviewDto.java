package com.smartspend.charts.dtos;

import java.math.BigDecimal;
import java.util.List;

/**
 * Foto global de todas las cuentas del usuario en un período (mes o año).
 * Los traspasos entre cuentas y los ajustes de deudas no cuentan como ingreso ni gasto.
 *
 * @param month          1-12, o null si el período es el año completo
 * @param totalBalance   suma del saldo actual de todas las cuentas (no depende del período)
 * @param net            income - expenses del período
 * @param topCategories  categorías de gasto del período sumando cuentas, de mayor a menor
 */
public record GlobalOverviewDto(
    int year,
    Integer month,
    BigDecimal totalBalance,
    /** Suma del efectivo de todas las cuentas (se muestra aparte del saldo bancario) */
    BigDecimal totalCash,
    BigDecimal income,
    BigDecimal expenses,
    BigDecimal net,
    List<AccountSummary> accounts,
    List<CategorySummary> topCategories
) {
    /** expenseShare: % del gasto total del período que corresponde a esta cuenta */
    public record AccountSummary(
        Long id,
        String name,
        BigDecimal balance,
        BigDecimal cashBalance,
        BigDecimal income,
        BigDecimal expenses,
        BigDecimal net,
        int expenseShare
    ) {}

    /** percentage: % del gasto total del período */
    public record CategorySummary(
        Long id,
        String name,
        String color,
        String icon,
        BigDecimal amount,
        int percentage
    ) {}
}
