package com.smartspend.bankAccount.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/** Retirada de cajero o ingreso de efectivo en el banco */
public record CashOperationDto(
    @NotNull(message = "El importe es obligatorio")
    @DecimalMin(value = "0.01", message = "El importe debe ser mayor que 0")
    @Digits(integer = 8, fraction = 2, message = "El importe admite como máximo 2 decimales")
    BigDecimal amount,
    /** Opcional; hoy por defecto */
    LocalDate date
) {}
