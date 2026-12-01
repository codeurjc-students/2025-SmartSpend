package com.smartspend.budget.dtos;

import java.math.BigDecimal;
import java.util.List;

/**
 * Presupuestos de un mes (todas las cuentas del usuario).
 *
 * @param totalSpent    gasto total del mes (todas las categorías, sin traspasos)
 * @param total         presupuesto total del mes, o null si el usuario no lo ha definido
 * @param categories    presupuestos por categoría
 * @param daysElapsed   días transcurridos del mes (0 si es futuro, todos si es pasado) para el ritmo de gasto
 */
public record BudgetOverviewDto(
    int year,
    int month,
    int daysInMonth,
    int daysElapsed,
    BigDecimal totalSpent,
    BudgetStatusDto total,
    List<BudgetStatusDto> categories
) {}
