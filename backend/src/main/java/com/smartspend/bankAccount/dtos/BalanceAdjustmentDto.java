package com.smartspend.bankAccount.dtos;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Cuadrar el saldo del banco (BANK) o del efectivo (CASH) a un valor real.
 * Se registra un ajuste que no cuenta en las estadísticas.
 */
public record BalanceAdjustmentDto(
    @NotNull(message = "Indica qué saldo quieres cuadrar")
    Target target,
    @NotNull(message = "El nuevo saldo es obligatorio")
    @Digits(integer = 10, fraction = 2, message = "El saldo admite como máximo 2 decimales")
    BigDecimal newBalance
) {
    public enum Target { BANK, CASH }
}
