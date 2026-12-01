package com.smartspend.transaction;

/**
 * Movimientos técnicos que mueven dinero sin ser ingreso ni gasto real (excludeFromStats = true).
 * - CASH_WITHDRAWAL: retirada de cajero (banco -, efectivo +)
 * - CASH_DEPOSIT: ingreso de efectivo en el banco (efectivo -, banco +)
 * - BALANCE_ADJUSTMENT: ajuste manual del saldo del banco o del efectivo (paidWithCash indica cuál)
 */
public enum SpecialTransactionType {
    CASH_WITHDRAWAL,
    CASH_DEPOSIT,
    BALANCE_ADJUSTMENT
}
