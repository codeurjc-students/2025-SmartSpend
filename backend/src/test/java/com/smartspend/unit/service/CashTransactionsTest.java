package com.smartspend.unit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.smartspend.bankAccount.BankAccount;
import com.smartspend.bankAccount.BankAccountRepository;
import com.smartspend.bankAccount.CashService;
import com.smartspend.bankAccount.dtos.BalanceAdjustmentDto;
import com.smartspend.bankAccount.dtos.CashOperationDto;
import com.smartspend.category.Category;
import com.smartspend.category.CategoryRepository;
import com.smartspend.config.ImageUtils;
import com.smartspend.transaction.Debt;
import com.smartspend.transaction.DebtRepository;
import com.smartspend.transaction.Recurrence;
import com.smartspend.transaction.SpecialTransactionType;
import com.smartspend.transaction.Transaction;
import com.smartspend.transaction.TransactionMapper;
import com.smartspend.transaction.TransactionRepository;
import com.smartspend.transaction.TransactionService;
import com.smartspend.transaction.TransactionType;
import com.smartspend.transaction.dtos.CreateTransactionDto;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

/**
 * Efectivo por cuenta: criterios de aceptación del refinamiento
 * (gasto en efectivo, saldo negativo, retirada, borrado) y casos límite.
 */
@ExtendWith(MockitoExtension.class)
class CashTransactionsTest {

    private static final String EMAIL = "cash@example.com";

    @Mock private TransactionRepository transactionRepository;
    @Mock private UserRepository userRepository;
    @Mock private BankAccountRepository bankAccountRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private DebtRepository debtRepository;
    @Mock private ImageUtils imageUtils;
    @Mock private TransactionMapper transactionMapper;

    @InjectMocks private TransactionService transactionService;

    private CashService cashService;
    private User user;
    private BankAccount account;
    private Category food;

    @BeforeEach
    void setUp() {
        user = new User("Ana", EMAIL, "x");
        user.setUserId(1L);
        account = new BankAccount(user, "Principal", new BigDecimal("500.00"));
        account.setId(1L);
        account.setCashBalance(new BigDecimal("50.00"));
        food = new Category("Comida", "", "#e74c3c", TransactionType.EXPENSE, "🛒");
        food.setId(10L);

        cashService = new CashService(bankAccountRepository, transactionRepository, categoryRepository,
            userRepository, transactionService, transactionMapper);

        lenient().when(userRepository.findByUserEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(bankAccountRepository.findById(1L)).thenReturn(Optional.of(account));
        lenient().when(bankAccountRepository.findByIdAndUser_UserId(1L, 1L)).thenReturn(Optional.of(account));
        lenient().when(categoryRepository.findById(10L)).thenReturn(Optional.of(food));
        lenient().when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(transactionMapper.toResponseDto(any())).thenReturn(new com.smartspend.transaction.dtos.TransactionResponseDto(
            1L, "t", null, BigDecimal.ONE, null, null, LocalDate.now(), TransactionType.EXPENSE, Recurrence.NONE,
            1L, "Principal", food, false, List.of(), false, null, null, null));
        lenient().when(categoryRepository.findFirstByNameAndTypeAndIsDefaultTrue(any(), any()))
            .thenAnswer(inv -> Optional.of(new Category(inv.getArgument(0), "", "#64748b", inv.getArgument(1), "💵")));
    }

    private CreateTransactionDto expense(String amount, Boolean cash) {
        return new CreateTransactionDto("Café", null, new BigDecimal(amount), TransactionType.EXPENSE,
            LocalDate.of(2026, 6, 1), Recurrence.NONE, 1L, 10L, null, false, null, cash);
    }

    private Transaction savedCashExpense(String amount) {
        Transaction t = Transaction.builder()
            .id(99L).title("Café").amount(new BigDecimal(amount)).type(TransactionType.EXPENSE)
            .date(LocalDate.of(2026, 6, 1)).category(food).account(account).paidWithCash(true).build();
        return t;
    }

    // ------------------------------------------------------------ criterios del refinamiento

    @Test
    @DisplayName("Criterio 1: un gasto en efectivo baja el efectivo y no toca el banco")
    void cashExpenseOnlyTouchesCash() {
        transactionService.saveTransaction(expense("10.00", true), EMAIL);

        assertEquals(0, new BigDecimal("40.00").compareTo(account.getCashBalance()));
        assertEquals(0, new BigDecimal("500.00").compareTo(account.getCurrentBalance()));
    }

    @Test
    @DisplayName("Un gasto con tarjeta sigue bajando solo el banco")
    void cardExpenseOnlyTouchesBank() {
        transactionService.saveTransaction(expense("10.00", false), EMAIL);

        assertEquals(0, new BigDecimal("50.00").compareTo(account.getCashBalance()));
        assertEquals(0, new BigDecimal("490.00").compareTo(account.getCurrentBalance()));
    }

    @Test
    @DisplayName("Criterio 2: el efectivo puede quedar en negativo sin bloquear la operación")
    void cashCanGoNegative() {
        account.setCashBalance(new BigDecimal("5.00"));

        transactionService.saveTransaction(expense("20.00", true), EMAIL);

        assertEquals(0, new BigDecimal("-15.00").compareTo(account.getCashBalance()));
    }

    @Test
    @DisplayName("Criterio 3: retirada de 100 € -> banco 400, efectivo +100, excluida de estadísticas")
    void withdrawal() {
        account.setCashBalance(new BigDecimal("20.00"));
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);

        cashService.withdraw(EMAIL, 1L, new CashOperationDto(new BigDecimal("100.00"), null));

        assertEquals(0, new BigDecimal("400.00").compareTo(account.getCurrentBalance()));
        assertEquals(0, new BigDecimal("120.00").compareTo(account.getCashBalance()));
        verify(transactionRepository).save(captor.capture());
        Transaction t = captor.getValue();
        assertTrue(t.getExcludeFromStats());
        assertEquals(SpecialTransactionType.CASH_WITHDRAWAL, t.getSpecialType());
    }

    @Test
    @DisplayName("Retirar más de lo que hay en el banco se bloquea")
    void withdrawalWithoutFundsIsBlocked() {
        assertThrows(IllegalArgumentException.class,
            () -> cashService.withdraw(EMAIL, 1L, new CashOperationDto(new BigDecimal("600.00"), null)));
        assertEquals(0, new BigDecimal("500.00").compareTo(account.getCurrentBalance()));
        verify(transactionRepository, never()).save(any());
    }

    @Test
    @DisplayName("Criterio 4: borrar un gasto en efectivo devuelve el dinero solo al efectivo")
    void deletingCashExpenseRestoresCash() {
        account.setCashBalance(new BigDecimal("35.00"));
        when(transactionRepository.findById(99L)).thenReturn(Optional.of(savedCashExpense("15.00")));

        transactionService.deleteTransaction(99L, EMAIL);

        assertEquals(0, new BigDecimal("50.00").compareTo(account.getCashBalance()));
        assertEquals(0, new BigDecimal("500.00").compareTo(account.getCurrentBalance()));
    }

    // ------------------------------------------------------------ casos límite

    @Test
    @DisplayName("Borrar una retirada revierte banco y efectivo a la vez")
    void deletingWithdrawalRevertsBoth() {
        account.setCurrentBalance(new BigDecimal("400.00"));
        account.setCashBalance(new BigDecimal("120.00"));
        Transaction withdrawal = Transaction.builder().id(50L).title("Retirada de efectivo").amount(new BigDecimal("100.00"))
            .type(TransactionType.EXPENSE).specialType(SpecialTransactionType.CASH_WITHDRAWAL).excludeFromStats(true)
            .date(LocalDate.now()).category(food).account(account).build();
        when(transactionRepository.findById(50L)).thenReturn(Optional.of(withdrawal));

        transactionService.deleteTransaction(50L, EMAIL);

        assertEquals(0, new BigDecimal("500.00").compareTo(account.getCurrentBalance()));
        assertEquals(0, new BigDecimal("20.00").compareTo(account.getCashBalance()));
    }

    @Test
    @DisplayName("Ingresar efectivo en el banco: efectivo -, banco +; bloqueado si no hay tanto efectivo")
    void deposit() {
        cashService.deposit(EMAIL, 1L, new CashOperationDto(new BigDecimal("30.00"), null));
        assertEquals(0, new BigDecimal("20.00").compareTo(account.getCashBalance()));
        assertEquals(0, new BigDecimal("530.00").compareTo(account.getCurrentBalance()));

        assertThrows(IllegalArgumentException.class,
            () -> cashService.deposit(EMAIL, 1L, new CashOperationDto(new BigDecimal("25.00"), null)));
    }

    @Test
    @DisplayName("Cuadrar el efectivo o el banco crea un ajuste fuera de estadísticas")
    void adjustBalances() {
        ArgumentCaptor<Transaction> captor = ArgumentCaptor.forClass(Transaction.class);

        cashService.adjust(EMAIL, 1L, new BalanceAdjustmentDto(BalanceAdjustmentDto.Target.CASH, new BigDecimal("32.50")));
        assertEquals(0, new BigDecimal("32.50").compareTo(account.getCashBalance()));
        assertEquals(0, new BigDecimal("500.00").compareTo(account.getCurrentBalance()));

        cashService.adjust(EMAIL, 1L, new BalanceAdjustmentDto(BalanceAdjustmentDto.Target.BANK, new BigDecimal("510.00")));
        assertEquals(0, new BigDecimal("510.00").compareTo(account.getCurrentBalance()));

        verify(transactionRepository, org.mockito.Mockito.times(2)).save(captor.capture());
        List<Transaction> saved = captor.getAllValues();
        assertTrue(saved.get(0).isCash());
        assertEquals(TransactionType.EXPENSE, saved.get(0).getType());
        assertTrue(saved.get(0).getExcludeFromStats());
        assertEquals(TransactionType.INCOME, saved.get(1).getType());

        assertThrows(IllegalArgumentException.class,
            () -> cashService.adjust(EMAIL, 1L, new BalanceAdjustmentDto(BalanceAdjustmentDto.Target.BANK, new BigDecimal("510.00"))));
    }

    @Test
    @DisplayName("Editar un gasto de tarjeta a efectivo mueve el importe del banco al efectivo")
    void editingSwitchesPocket() {
        Transaction card = Transaction.builder().id(77L).title("Súper").amount(new BigDecimal("20.00"))
            .type(TransactionType.EXPENSE).date(LocalDate.now()).category(food).account(account).paidWithCash(false).build();
        account.setCurrentBalance(new BigDecimal("480.00"));
        when(transactionRepository.findById(77L)).thenReturn(Optional.of(card));

        transactionService.updateTransaction(77L, expense("25.00", true), EMAIL);

        assertEquals(0, new BigDecimal("500.00").compareTo(account.getCurrentBalance()));
        assertEquals(0, new BigDecimal("25.00").compareTo(account.getCashBalance()));
    }

    @Test
    @DisplayName("No se puede editar un movimiento de otro usuario ni una retirada")
    void editingIsProtected() {
        User other = new User("Otro", "other@example.com", "x");
        other.setUserId(2L);
        BankAccount foreign = new BankAccount(other, "Ajena", new BigDecimal("100.00"));
        Transaction foreignTx = Transaction.builder().id(5L).title("Ajeno").amount(BigDecimal.TEN)
            .type(TransactionType.EXPENSE).date(LocalDate.now()).category(food).account(foreign).build();
        when(transactionRepository.findById(5L)).thenReturn(Optional.of(foreignTx));
        assertThrows(RuntimeException.class, () -> transactionService.updateTransaction(5L, expense("1.00", false), EMAIL));
        assertEquals(0, new BigDecimal("100.00").compareTo(foreign.getCurrentBalance()));

        Transaction withdrawal = Transaction.builder().id(6L).title("Retirada de efectivo").amount(BigDecimal.TEN)
            .type(TransactionType.EXPENSE).specialType(SpecialTransactionType.CASH_WITHDRAWAL)
            .date(LocalDate.now()).category(food).account(account).build();
        when(transactionRepository.findById(6L)).thenReturn(Optional.of(withdrawal));
        assertThrows(IllegalArgumentException.class, () -> transactionService.updateTransaction(6L, expense("1.00", false), EMAIL));
    }

    @Test
    @DisplayName("Una deuda cobrada en efectivo sube el efectivo; cobrada por banco, el banco")
    void debtRepaymentPocket() {
        Transaction shared = Transaction.builder().id(30L).title("Cena").amount(new BigDecimal("60.00"))
            .type(TransactionType.EXPENSE).date(LocalDate.now()).category(food).account(account).build();
        Debt cashDebt = Debt.builder().id(1L).name("Luis").amount(new BigDecimal("20.00")).isPaid(false).transaction(shared).build();
        Debt bankDebt = Debt.builder().id(2L).name("Marta").amount(new BigDecimal("15.00")).isPaid(false).transaction(shared).build();
        when(transactionRepository.findById(30L)).thenReturn(Optional.of(shared));
        when(debtRepository.findById(1L)).thenReturn(Optional.of(cashDebt));
        when(debtRepository.findById(2L)).thenReturn(Optional.of(bankDebt));

        transactionService.markDebtAsPaid(30L, 1L, EMAIL, true);
        transactionService.markDebtAsPaid(30L, 2L, EMAIL, false);

        assertEquals(0, new BigDecimal("70.00").compareTo(account.getCashBalance()));
        assertEquals(0, new BigDecimal("515.00").compareTo(account.getCurrentBalance()));
    }
}
