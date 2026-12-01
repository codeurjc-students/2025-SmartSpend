package com.smartspend.savings.dtos;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

public record SavingsGoalRequestDto(
    @NotNull(message = "El importe de la meta es obligatorio")
    @DecimalMin(value = "0.01", message = "La meta de ahorro debe ser mayor que 0")
    @DecimalMax(value = "99999999.99", message = "La meta de ahorro es demasiado alta")
    @Digits(integer = 8, fraction = 2, message = "La meta admite como máximo 2 decimales")
    BigDecimal amount
) {}
