package com.smartspend.budget.dtos;

import java.math.BigDecimal;

/**
 * Estado de un presupuesto en un mes concreto.
 * Para el presupuesto total, categoryId/categoryName/... son null y spent es el gasto total del mes.
 * status: OK (< 80 %), WARNING (80-100 %), EXCEEDED (> 100 %)
 */
public record BudgetStatusDto(
    Long id,
    Long categoryId,
    String categoryName,
    String categoryColor,
    String categoryIcon,
    BigDecimal amount,
    BigDecimal spent,
    BigDecimal remaining,
    int percentage,
    String status
) {}
