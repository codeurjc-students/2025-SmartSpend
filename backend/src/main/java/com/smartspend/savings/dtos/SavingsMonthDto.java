package com.smartspend.savings.dtos;

import java.math.BigDecimal;

/** Ingresos, gastos y ahorro (ingresos - gastos) de un mes */
public record SavingsMonthDto(
    int year,
    int month,
    BigDecimal income,
    BigDecimal expenses,
    BigDecimal savings
) {}
