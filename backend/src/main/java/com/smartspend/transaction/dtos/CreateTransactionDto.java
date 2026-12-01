package com.smartspend.transaction.dtos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import com.smartspend.transaction.Recurrence;
import com.smartspend.transaction.TransactionType;

public record CreateTransactionDto(
    String title,
    String description,
    BigDecimal amount,
    TransactionType type,
    LocalDate date,
    Recurrence recurrence,
    Long accountId,
    Long categoryId,
    BigDecimal personalAmount,
    Boolean excludeFromStats,
    List<DebtDto> debts,
    /** true = pagado/cobrado en efectivo (afecta al efectivo de la cuenta, no al banco) */
    Boolean paidWithCash
) {
    public CreateTransactionDto(String title, String description, BigDecimal amount, TransactionType type,
                                LocalDate date, Recurrence recurrence, Long accountId, Long categoryId,
                                BigDecimal personalAmount, Boolean excludeFromStats, List<DebtDto> debts) {
        this(title, description, amount, type, date, recurrence, accountId, categoryId,
             personalAmount, excludeFromStats, debts, null);
    }
}
