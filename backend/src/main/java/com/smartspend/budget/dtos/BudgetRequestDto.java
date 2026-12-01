package com.smartspend.budget.dtos;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

public record BudgetRequestDto(
    /** Al crear: id de la categoría o null para el presupuesto total del mes. Se ignora al editar */
    Long categoryId,

    @NotNull(message = "El importe del presupuesto es obligatorio")
    @DecimalMin(value = "0.01", message = "El presupuesto debe ser mayor que 0")
    @DecimalMax(value = "99999999.99", message = "El presupuesto es demasiado alto")
    @Digits(integer = 8, fraction = 2, message = "El presupuesto admite como máximo 2 decimales")
    BigDecimal amount
) {}
