package com.smartspend.bankAccount.dtos;

import java.math.BigDecimal;

public record CreateBankAccountDTO(
    String accountName,
    BigDecimal initialBalance,
    /** Efectivo que el usuario tiene ahora asociado a esta cuenta (opcional, 0 por defecto) */
    BigDecimal initialCash
) {
    public CreateBankAccountDTO(String accountName, BigDecimal initialBalance) {
        this(accountName, initialBalance, null);
    }
}
