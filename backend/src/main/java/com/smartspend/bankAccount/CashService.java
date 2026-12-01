package com.smartspend.bankAccount;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartspend.bankAccount.dtos.BalanceAdjustmentDto;
import com.smartspend.bankAccount.dtos.CashOperationDto;
import com.smartspend.category.Category;
import com.smartspend.category.CategoryRepository;
import com.smartspend.category.InternalCategories;
import com.smartspend.transaction.Recurrence;
import com.smartspend.transaction.SpecialTransactionType;
import com.smartspend.transaction.Transaction;
import com.smartspend.transaction.TransactionMapper;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionService;
import com.smartspend.transaction.TransactionType;
import com.smartspend.transaction.dtos.TransactionResponseDto;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

import jakarta.persistence.EntityNotFoundException;

/**
 * Operaciones de efectivo de una cuenta. Todas generan movimientos técnicos que no cuentan
 * como ingreso ni gasto (excludeFromStats = true):
 * - Retirar del cajero: banco -, efectivo + (se bloquea si no hay saldo en el banco)
 * - Ingresar efectivo en el banco: efectivo -, banco + (se bloquea si no hay tanto efectivo)
 * - Cuadrar saldo del banco o del efectivo a su valor real
 */
@Service
public class CashService {

    private final BankAccountRepository bankAccountRepository;
    private final TransactionRepository transactionRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final TransactionService transactionService;
    private final TransactionMapper transactionMapper;

    public CashService(BankAccountRepository bankAccountRepository, TransactionRepository transactionRepository,
                       CategoryRepository categoryRepository, UserRepository userRepository,
                       TransactionService transactionService, TransactionMapper transactionMapper) {
        this.bankAccountRepository = bankAccountRepository;
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
        this.userRepository = userRepository;
        this.transactionService = transactionService;
        this.transactionMapper = transactionMapper;
    }

    @Transactional
    public TransactionResponseDto withdraw(String userEmail, Long accountId, CashOperationDto request) {
        BankAccount account = ownedAccount(userEmail, accountId);
        BigDecimal amount = request.amount();
        if (TransactionService.balanceOf(account, false).compareTo(amount) < 0) {
            throw new IllegalArgumentException("Saldo insuficiente en el banco para retirar " + amount.toPlainString() + " €.");
        }
        Transaction t = technical(account, "Retirada de efectivo", "Retirada de cajero", amount, TransactionType.EXPENSE,
            InternalCategories.CASH, SpecialTransactionType.CASH_WITHDRAWAL, false, request.date());
        return save(t, account);
    }

    @Transactional
    public TransactionResponseDto deposit(String userEmail, Long accountId, CashOperationDto request) {
        BankAccount account = ownedAccount(userEmail, accountId);
        BigDecimal amount = request.amount();
        if (TransactionService.balanceOf(account, true).compareTo(amount) < 0) {
            throw new IllegalArgumentException("No tienes tanto efectivo en esta cuenta: puedes ingresar como máximo "
                + TransactionService.balanceOf(account, true).max(BigDecimal.ZERO).toPlainString() + " €.");
        }
        Transaction t = technical(account, "Ingreso de efectivo", "Efectivo ingresado en el banco", amount, TransactionType.INCOME,
            InternalCategories.CASH, SpecialTransactionType.CASH_DEPOSIT, true, request.date());
        return save(t, account);
    }

    @Transactional
    public TransactionResponseDto adjust(String userEmail, Long accountId, BalanceAdjustmentDto request) {
        BankAccount account = ownedAccount(userEmail, accountId);
        boolean cash = request.target() == BalanceAdjustmentDto.Target.CASH;
        BigDecimal current = TransactionService.balanceOf(account, cash);
        BigDecimal diff = request.newBalance().subtract(current);
        if (diff.signum() == 0) {
            throw new IllegalArgumentException("El saldo ya es " + current.toPlainString() + " €: no hay nada que cuadrar.");
        }
        TransactionType type = diff.signum() > 0 ? TransactionType.INCOME : TransactionType.EXPENSE;
        String description = (cash ? "Efectivo" : "Banco") + " corregido de " + current.toPlainString()
            + " € a " + request.newBalance().toPlainString() + " €";
        Transaction t = technical(account, "Ajuste de saldo", description, diff.abs(), type,
            InternalCategories.ADJUSTMENT, SpecialTransactionType.BALANCE_ADJUSTMENT, cash, null);
        return save(t, account);
    }

    // ------------------------------------------------------------------

    private Transaction technical(BankAccount account, String title, String description, BigDecimal amount,
                                  TransactionType type, String categoryName, SpecialTransactionType special,
                                  boolean beforeFromCash, LocalDate date) {
        return Transaction.builder()
            .title(title)
            .description(description)
            .amount(amount)
            .effectiveAmount(amount)
            .date(date != null ? date : LocalDate.now())
            .type(type)
            .recurrence(Recurrence.NONE)
            .isRecurringSeriesParent(false)
            .category(internalCategory(categoryName, type))
            .account(account)
            .excludeFromStats(true)
            .specialType(special)
            // En el ajuste indica qué saldo se corrige; en retirada/ingreso el efecto lo marca specialType
            .paidWithCash(special == SpecialTransactionType.BALANCE_ADJUSTMENT && beforeFromCash)
            .beforeBalance(TransactionService.balanceOf(account, beforeFromCash))
            .build();
    }

    private TransactionResponseDto save(Transaction t, BankAccount account) {
        transactionService.upadateAccountBalance(t, account);
        bankAccountRepository.save(account);
        return transactionMapper.toResponseDto(transactionRepository.save(t));
    }

    /** Categoría interna del sistema; se crea si faltara (bases de datos antiguas o locales) */
    private Category internalCategory(String name, TransactionType type) {
        return categoryRepository.findFirstByNameAndTypeAndIsDefaultTrue(name, type)
            .orElseGet(() -> categoryRepository.save(new Category(name, name, "#64748b", type,
                InternalCategories.CASH.equals(name) ? "💵" : "⚖️")));
    }

    private BankAccount ownedAccount(String userEmail, Long accountId) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new EntityNotFoundException("Usuario no encontrado"));
        return bankAccountRepository.findByIdAndUser_UserId(accountId, user.getUserId())
            .orElseThrow(() -> new EntityNotFoundException("Cuenta no encontrada"));
    }
}
