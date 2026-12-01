package com.smartspend.savings.dtos;

import java.math.BigDecimal;
import java.util.List;

/**
 * Ahorro de un mes y su histórico (todas las cuentas del usuario, sin traspasos).
 *
 * @param savingsRate     % del ingreso que se ha ahorrado (null si no hubo ingresos)
 * @param goal            meta de ahorro mensual, o null si no hay
 * @param goalPercentage  % de la meta conseguido (0 si no hay meta o el ahorro es negativo)
 * @param history         meses anteriores + el mes pedido, del más antiguo al más reciente
 * @param accumulated     suma del ahorro de todos los meses del histórico
 */
public record SavingsOverviewDto(
    int year,
    int month,
    BigDecimal income,
    BigDecimal expenses,
    BigDecimal savings,
    Integer savingsRate,
    BigDecimal goal,
    int goalPercentage,
    List<SavingsMonthDto> history,
    BigDecimal accumulated
) {}
