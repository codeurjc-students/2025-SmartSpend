package com.smartspend.transaction;

import java.io.IOException;
import java.lang.annotation.Repeatable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartspend.bankAccount.BankAccount;
import com.smartspend.bankAccount.BankAccountRepository;
import com.smartspend.category.Category;
import com.smartspend.category.CategoryRepository;
import com.smartspend.config.ImageUtils;
import com.smartspend.transaction.dtos.CreateTransactionDto;
import com.smartspend.transaction.dtos.CreateTransactionWithImageDto;
import com.smartspend.transaction.dtos.DebtDto;
import com.smartspend.transaction.dtos.PendingDebtSummaryDto;
import com.smartspend.transaction.dtos.RecurringTreeResponseDto;
import com.smartspend.transaction.dtos.TransactionResponseDto;
import com.smartspend.transaction.dtos.TransferRequestDto;
import com.smartspend.transaction.dtos.TransferResponseDto;
import com.smartspend.user.User;
import com.smartspend.user.UserRepository;

@Service 
public class TransactionService {

    private static final String TRANSFER_EXPENSE_CATEGORY_NAME = "Traspaso (Salida)";
    private static final String TRANSFER_INCOME_CATEGORY_NAME = "Traspaso (Entrada)";
    
    @Autowired
    private DebtRepository debtRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired 
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired 
    private ImageUtils imageUtils;

    @Autowired
    private TransactionMapper transactionMapper;


    public Optional<TransactionResponseDto> getTransactionById(Long transactionId) {
        return transactionRepository.findById(transactionId)
                .map(transactionMapper::toResponseDto);
    }

    /** Solo devuelve el movimiento si pertenece a una cuenta del usuario */
    public Optional<TransactionResponseDto> getTransactionByIdForUser(Long transactionId, String userEmail) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));
        return transactionRepository.findById(transactionId)
                .filter(t -> t.getAccount().getUser().getUserId().equals(user.getUserId()))
                .map(transactionMapper::toResponseDto);
    }

    @Transactional
    public TransactionResponseDto markDebtAsPaid(Long transactionId, Long debtId, String userEmail) {
        return markDebtAsPaid(transactionId, debtId, userEmail, false);
    }

    /**
     * Marca una deuda como cobrada. receivedInCash indica si el amigo pagó su parte en efectivo
     * (sube el efectivo de la cuenta) o por banco/tarjeta (sube el saldo del banco).
     */
    @Transactional
    public TransactionResponseDto markDebtAsPaid(Long transactionId, Long debtId, String userEmail, Boolean receivedInCash) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));

        Transaction transaction = transactionRepository.findById(transactionId)
            .orElseThrow(() -> new RuntimeException("Transaction not found"));

        BankAccount account = transaction.getAccount();
        if (!account.getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to update this debt");
        }

        Debt debt = debtRepository.findById(debtId)
            .orElseThrow(() -> new RuntimeException("Debt not found"));

        if (!debt.getTransaction().getId().equals(transactionId)) {
            throw new RuntimeException("Debt does not belong to transaction");
        }

        if (Boolean.TRUE.equals(debt.getIsPaid())) {
            return transactionMapper.toResponseDto(transaction);
        }

        debt.setIsPaid(true);
        debtRepository.save(debt);

        String adjustmentTitle = truncateToMaxLength("Ajuste deuda: " + debt.getName(), 30);
        String adjustmentDescription = truncateToMaxLength(
            "Cobro de deuda de '" + transaction.getTitle() + "'",
            100
        );

        Transaction adjustmentTransaction = Transaction.builder()
            .title(adjustmentTitle)
            .description(adjustmentDescription)
            .amount(debt.getAmount())
            .effectiveAmount(debt.getAmount())
            .excludeFromStats(true)
            .date(LocalDate.now())
            .type(TransactionType.INCOME)
            .recurrence(Recurrence.NONE)
            .category(transaction.getCategory())
            .account(account)
            .beforeBalance(balanceOf(account, Boolean.TRUE.equals(receivedInCash)))
            .isRecurringSeriesParent(false)
            .paidWithCash(Boolean.TRUE.equals(receivedInCash))
            .build();

        upadateAccountBalance(adjustmentTransaction, account);
        bankAccountRepository.save(account);
        transactionRepository.save(adjustmentTransaction);

        return transactionMapper.toResponseDto(transaction);
    }

    private String truncateToMaxLength(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    public List<TransactionResponseDto> findAll(String email) {

        User user = userRepository.findByUserEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        
        List<Transaction> transactions = transactionRepository.findByAccount_User_UserIdOrderByDateDesc(user.getUserId());
        
        return transactions.stream()
                .map(transactionMapper::toResponseDto)
                .collect(Collectors.toList());
    }

    public List<TransactionResponseDto> getRecentTransactionsByAccount(Long accountId, int limit, String email) {
        User user = userRepository.findByUserEmail(email).orElseThrow(() -> new RuntimeException("User not found"));

        BankAccount account = bankAccountRepository.findByIdAndUser_UserId(accountId, user.getUserId())
            .orElseThrow(() -> new RuntimeException("Bank account not found"));

        List<Transaction> transactions = transactionRepository.findByAccountIdAndLimit(accountId, limit);
        
        return transactions.stream()
                .map(transactionMapper::toResponseDto)
                .collect(Collectors.toList());
    }

    public List<RecurringTreeResponseDto> getRecurringTreeByAccount(Long accountId, String userEmail) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));

        BankAccount account = bankAccountRepository.findById(accountId)
            .orElseThrow(() -> new RuntimeException("Bank account not found"));

        if (!account.getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to access this account");
        }

        List<Transaction> recurringParents = transactionRepository.findRecurringParentsWithChildrenByAccountId(accountId);

        return recurringParents.stream()
            .map(parent -> new RecurringTreeResponseDto(
                parent.getId(),
                parent.getTitle(),
                parent.getAmount(),
                parent.getRecurrence(),
                parent.getNextRecurrenceDate(),
                parent.getChildTransactions() == null
                    ? List.of()
                    : parent.getChildTransactions().stream()
                        .sorted(Comparator.comparing(Transaction::getDate).reversed())
                        .map(child -> new RecurringTreeResponseDto.ChildTransactionDto(
                            child.getId(),
                            child.getDate(),
                            child.getAmount()
                        ))
                        .collect(Collectors.toList())
            ))
            .collect(Collectors.toList());
    }

    public Page<TransactionResponseDto> getTransactionsByAccount(Long accountId, String userEmail, String search, String type, String dateFrom, String dateTo, BigDecimal minAmount, BigDecimal maxAmount, Long categoryId, Boolean isPending, Pageable pageable) {
        return getTransactionsByAccount(accountId, userEmail, search, type, dateFrom, dateTo, minAmount, maxAmount, categoryId, isPending, null, pageable);
    }

    public Page<TransactionResponseDto> getTransactionsByAccount(Long accountId, String userEmail, String search, String type, String dateFrom, String dateTo, BigDecimal minAmount, BigDecimal maxAmount, Long categoryId, Boolean isPending, String paymentMethod, Pageable pageable) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));
        
        BankAccount account = bankAccountRepository.findById(accountId)
            .orElseThrow(() -> new RuntimeException("Bank account not found"));

        if (!account.getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to access this account");
        }

        LocalDate parsedDateFrom = null;
        LocalDate parsedDateTo = null;
        
        try {
            if (dateFrom != null && !dateFrom.trim().isEmpty()) {
                parsedDateFrom = LocalDate.parse(dateFrom);
            }
            if (dateTo != null && !dateTo.trim().isEmpty()) {
                parsedDateTo = LocalDate.parse(dateTo);
            }
        } catch (Exception e) {
         
        }
        
        Specification<Transaction> spec = TransactionSpecification.filterTransactions(
            accountId, search, type, parsedDateFrom, parsedDateTo, minAmount, maxAmount, categoryId, isPending, paymentMethod
        );

        Page<Transaction> transactions = transactionRepository.findAll(spec, pageable);
        
        return transactions.map(transactionMapper::toResponseDto);
    }

    public List<PendingDebtSummaryDto> getPendingDebtsSummary(String userEmail, int limit) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));

        return debtRepository
            .findPendingDebtsByUserId(user.getUserId(), PageRequest.of(0, limit))
            .stream()
            .map(debt -> new PendingDebtSummaryDto(
                debt.getId(),
                debt.getTransaction().getId(),
                debt.getTransaction().getTitle(),
                debt.getName(),
                debt.getAmount(),
                debt.getTransaction().getDate(),
                debt.getTransaction().getAccount().getId(),
                debt.getTransaction().getAccount().getAccountName()
            ))
            .collect(Collectors.toList());
    }

    @Transactional
    public void deleteTransaction(Long transactionId, String email) {
        System.out.println("DEBUG: Iniciando deleteTransaction para ID=" + transactionId + ", email=" + email);

        User user = userRepository.findByUserEmail(email).orElseThrow(() -> new RuntimeException("User not found"));

        Transaction transaction = transactionRepository.findById(transactionId)
            .orElseThrow(() -> new RuntimeException("Transaction not found"));  

        BankAccount account = transaction.getAccount();
        if (!account.getUser().getUserId().equals(user.getUserId())) {
            System.err.println("DEBUG: Intento de borrado no autorizado por " + email);
            throw new RuntimeException("Unauthorized to delete this transaction");
        }

        System.out.println("DEBUG: Transacción encontrada: " + transaction.getTitle() + " (" + transaction.getType() + ")");

        // Deshace el efecto en el saldo correcto (banco o efectivo; retiradas y depósitos en ambos)
        revertAccountBalance(transaction, account);

        // Traspaso: se borra también la otra pata (si no, el dinero aparecería duplicado o desaparecería)
        findTransferTwin(transaction).ifPresent(twin -> {
            BankAccount twinAccount = twin.getAccount();
            revertAccountBalance(twin, twinAccount);
            bankAccountRepository.save(twinAccount);
            transactionRepository.delete(twin);
        });

        if (transaction.getType() == TransactionType.EXPENSE) {
            
            // ✅ ELIMINAR TRANSACCIONES DE AJUSTE (Si es un gasto con deudas pagadas)
            if (transaction.getSharedDebts() != null && !transaction.getSharedDebts().isEmpty()) {
                System.out.println("DEBUG: Procesando " + transaction.getSharedDebts().size() + " deudas compartidas");
                for (Debt debt : transaction.getSharedDebts()) {
                    if (Boolean.TRUE.equals(debt.getIsPaid())) {
                        String adjustmentTitle = truncateToMaxLength("Ajuste deuda: " + debt.getName(), 30);
                        System.out.println("DEBUG: Buscando ajustes con título: " + adjustmentTitle);
                        
                        List<Transaction> adjustments = transactionRepository.findAdjustments(
                            account.getId(), 
                            adjustmentTitle, 
                            debt.getAmount()
                        );
                        
                        System.out.println("DEBUG: Ajustes encontrados: " + adjustments.size());
                        // Solo el cobro de ESTE gasto (la descripción lleva su título) y uno por deuda:
                        // antes se borraban también cobros de otros gastos con el mismo deudor e importe
                        String expectedDescription = truncateToMaxLength("Cobro de deuda de '" + transaction.getTitle() + "'", 100);
                        adjustments = adjustments.stream()
                            .filter(a -> a.getDescription() == null || a.getDescription().equals(expectedDescription))
                            .limit(1)
                            .toList();
                        // Restar del balance y eliminar el ajuste encontrado
                        for (Transaction adj : adjustments) {
                            System.out.println("DEBUG: Eliminando ajuste ID=" + adj.getId() + ", amount=" + adj.getAmount());
                            revertAccountBalance(adj, account);
                            transactionRepository.delete(adj);
                        }
                    }
                }
            }
        }
        
        System.out.println("DEBUG: Guardando balance final: " + account.getCurrentBalance());
        bankAccountRepository.save(account);
        transactionRepository.delete(transaction);
        System.out.println("DEBUG: Borrado completado con éxito");
    }

    @Transactional
    public TransactionResponseDto saveTransaction(CreateTransactionDto transactionDto, String userEmail) {

        User user = userRepository.findByUserEmail(userEmail).orElseThrow(() -> new RuntimeException("User not found"));
        
        BankAccount account = bankAccountRepository.findById(transactionDto.accountId())
            .orElseThrow(() -> new RuntimeException("Bank account not found"));

        if (!account.getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to add transaction to this account");
        }


        LocalDate transactionDate = transactionDto.date() != null ? transactionDto.date() : LocalDate.now();

        Category category = categoryRepository.findById(transactionDto.categoryId())
            .orElseThrow(() -> new RuntimeException("Category not found"));
        
        // ✅ Lógica para recurrencia:
        boolean isRecurring = false;
        LocalDate nextRecurrenceDate = null;

        if (transactionDto.recurrence() != null && transactionDto.recurrence() != Recurrence.NONE) {
            isRecurring = true;
            nextRecurrenceDate = calculateNextRecurrenceDate(transactionDate, transactionDto.recurrence());
        }

        BigDecimal effectiveAmount = resolveEffectiveAmount(transactionDto.amount(), transactionDto.personalAmount(), transactionDto.debts());

        boolean cash = Boolean.TRUE.equals(transactionDto.paidWithCash());

        Transaction transaction = Transaction.builder()
            .title(transactionDto.title())
            .description(transactionDto.description())
            .amount(transactionDto.amount())
            .date(transactionDate)
            .type(transactionDto.type())
            .recurrence(transactionDto.recurrence() != null ? transactionDto.recurrence() : Recurrence.NONE)
            .category(category)
            .account(account)
            .paidWithCash(cash)
            .beforeBalance(balanceOf(account, cash))
            .isRecurringSeriesParent(isRecurring)
            .nextRecurrenceDate(nextRecurrenceDate)
            .effectiveAmount(effectiveAmount)
            .excludeFromStats(transactionDto.excludeFromStats() != null ? transactionDto.excludeFromStats() : false)
            .build();

        upadateAccountBalance(transaction, account);
        bankAccountRepository.save(account);
        Transaction savedTransaction = transactionRepository.save(transaction);
        savedTransaction = attachSharedDebts(savedTransaction, transactionDto.debts());

        return transactionMapper.toResponseDto(savedTransaction);

    }

    @Transactional
    public Optional<TransactionResponseDto> updateTransaction(Long transactionId, CreateTransactionDto transactionDto, String userEmail) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));

        Transaction transaction = transactionRepository.findById(transactionId)
            .orElseThrow(() -> new RuntimeException("Transaction not found"));

        // Seguridad: solo el dueño puede editar, y siempre sobre la cuenta del propio movimiento
        BankAccount account = transaction.getAccount();
        if (!account.getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to update this transaction");
        }
        if (transaction.getSpecialType() != null || Boolean.TRUE.equals(transaction.getExcludeFromStats())) {
            throw new IllegalArgumentException("Los traspasos, cobros de deudas, retiradas, ingresos de efectivo y ajustes no se pueden editar: bórralos y créalos de nuevo.");
        }

        validateAmount(transactionDto.amount());

        // 1. Deshacer el efecto del movimiento tal y como estaba
        revertAccountBalance(transaction, account);

        // 2. Actualizar los campos (sin tocar el id ni la cuenta)
        transaction.setTitle(transactionDto.title());
        transaction.setDescription(transactionDto.description());
        transaction.setAmount(transactionDto.amount());
        transaction.setEffectiveAmount(resolveEffectiveAmountForUpdate(transaction, transactionDto));
        transaction.setDate(transactionDto.date() != null ? transactionDto.date() : LocalDate.now());
        transaction.setType(transactionDto.type());
        transaction.setRecurrence(transactionDto.recurrence());
        if (transactionDto.paidWithCash() != null) {
            transaction.setPaidWithCash(transactionDto.paidWithCash());
        }

        Category category = categoryRepository.findById(transactionDto.categoryId())
            .orElseThrow(() -> new RuntimeException("Category not found"));
        transaction.setCategory(category);

        // 3. Aplicar el efecto nuevo (puede haber cambiado importe, tipo o banco/efectivo)
        upadateAccountBalance(transaction, account);
        Transaction updated = transactionRepository.save(transaction);
        bankAccountRepository.save(account);
        return Optional.of(transactionMapper.toResponseDto(updated));
    }

    private BigDecimal resolveEffectiveAmountForUpdate(Transaction existingTransaction, CreateTransactionDto transactionDto) {
        if (transactionDto.type() == TransactionType.INCOME) {
            return transactionDto.amount();
        }

        if (existingTransaction.getSharedDebts() != null && !existingTransaction.getSharedDebts().isEmpty()) {
            return existingTransaction.getEffectiveAmount() != null
                ? existingTransaction.getEffectiveAmount()
                : existingTransaction.getAmount();
        }

        return transactionDto.amount();
    }


    @Transactional
    public TransactionResponseDto saveTransactionWithImage(CreateTransactionWithImageDto transactionDto, String userEmail) {

    
        if (!imageUtils.isValidImage(transactionDto.getImageFile())) {
            throw new RuntimeException("Invalid image file");
        }

        User user = userRepository.findByUserEmail(userEmail).orElseThrow(() -> new RuntimeException("User not found"));

        BankAccount account = bankAccountRepository.findById(transactionDto.getAccountId())
            .orElseThrow(() -> new RuntimeException("Bank account not found"));

        // Seguridad: la cuenta debe ser del usuario (antes no se comprobaba en este endpoint)
        if (!account.getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to add transaction to this account");
        }
        
        Category category = categoryRepository.findById(transactionDto.getCategoryId())
            .orElseThrow(() -> new RuntimeException("Category not found"));
        
        // ✅ Lógica para recurrencia:
        boolean isRecurring = false;
        LocalDate nextRecurrenceDate = null;
        LocalDate transactionDate = transactionDto.getDate() != null ? transactionDto.getDate() : LocalDate.now();

        if (transactionDto.getRecurrence() != null && transactionDto.getRecurrence() != Recurrence.NONE) {
            isRecurring = true;
            nextRecurrenceDate = calculateNextRecurrenceDate(transactionDate, transactionDto.getRecurrence());
        }

        BigDecimal effectiveAmountWithImage = resolveEffectiveAmount(transactionDto.getAmount(), transactionDto.getPersonalAmount(), transactionDto.getDebts());

        Transaction transaction = Transaction.builder()
            .title(transactionDto.getTitle())
            .description(transactionDto.getDescription())
            .amount(transactionDto.getAmount())
            .date(transactionDate)
            .type(transactionDto.getType())
            .recurrence(transactionDto.getRecurrence() != null ? transactionDto.getRecurrence() : Recurrence.NONE)
            .category(category)
            .account(account)
            .paidWithCash(Boolean.TRUE.equals(transactionDto.getPaidWithCash()))
            .beforeBalance(balanceOf(account, Boolean.TRUE.equals(transactionDto.getPaidWithCash())))
            .isRecurringSeriesParent(isRecurring)
            .nextRecurrenceDate(nextRecurrenceDate)
            .effectiveAmount(effectiveAmountWithImage)
            .excludeFromStats(transactionDto.getExcludeFromStats() != null ? transactionDto.getExcludeFromStats() : false)
            .build();
        
        try {
            byte[] imageData = imageUtils.processImage(transactionDto.getImageFile());
            transaction.setImageData(imageData);
            transaction.setImageType(transactionDto.getImageFile().getContentType());
            transaction.setImageName(transactionDto.getImageFile().getOriginalFilename()); 

        } catch (IOException e) {
            throw new RuntimeException("Failed to process image file", e);
        }
        

        upadateAccountBalance(transaction, account);
        bankAccountRepository.save(account);
        Transaction savedTransactionWithImage = transactionRepository.save(transaction);
        savedTransactionWithImage = attachSharedDebts(savedTransactionWithImage, transactionDto.getDebts());

        return transactionMapper.toResponseDto(savedTransactionWithImage);

    }

    /** Importe obligatorio, positivo, con 2 decimales como máximo y dentro de la columna DECIMAL(10,2) */
    static void validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("El importe debe ser mayor que 0.");
        }
        if (amount.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("El importe admite como máximo 2 decimales.");
        }
        if (amount.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw new IllegalArgumentException("El importe es demasiado alto.");
        }
    }

    private BigDecimal resolveEffectiveAmount(BigDecimal total, BigDecimal personalAmount, List<DebtDto> debts) {
        validateAmount(total);
        if (debts == null || debts.isEmpty()) {
            return total;
        }
        BigDecimal pAmount = personalAmount != null ? personalAmount : BigDecimal.ZERO;
        if (pAmount.signum() < 0) {
            throw new IllegalArgumentException("Tu parte del gasto no puede ser negativa.");
        }
        for (DebtDto d : debts) {
            if (d.amount() == null || d.amount().signum() <= 0) {
                throw new IllegalArgumentException("Cada deuda debe tener un importe mayor que 0.");
            }
        }
        BigDecimal debtsTotal = debts.stream().map(DebtDto::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pAmount.add(debtsTotal).compareTo(total) != 0) {
            throw new RuntimeException("personalAmount + sum(debts) must equal amount");
        }
        return pAmount;
    }

    private Transaction attachSharedDebts(Transaction saved, List<DebtDto> debts) {
        if (debts == null || debts.isEmpty()) {
            return saved;
        }
        List<Debt> debtEntities = debts.stream()
            .map(dto -> Debt.builder()
                .name(dto.name())
                .amount(dto.amount())
                .isPaid(dto.isPaid() != null ? dto.isPaid() : false)
                .transaction(saved)
                .build())
            .collect(Collectors.toList());
        saved.setSharedDebts(debtEntities);
        return transactionRepository.save(saved);
    }

    /** Aplica el efecto de un movimiento al saldo de su cuenta (banco o efectivo) */
    public void upadateAccountBalance(Transaction transaction, BankAccount account) {
        applyBalanceImpact(transaction, account, 1);
    }

    /** Deshace el efecto de un movimiento (al borrarlo o antes de editarlo) */
    public void revertAccountBalance(Transaction transaction, BankAccount account) {
        applyBalanceImpact(transaction, account, -1);
    }

    private static boolean isTransferLeg(Transaction t) {
        return t.getCategory() != null && Boolean.TRUE.equals(t.getCategory().getIsDefault())
            && (com.smartspend.category.InternalCategories.TRANSFER_OUT.equals(t.getCategory().getName())
                || com.smartspend.category.InternalCategories.TRANSFER_IN.equals(t.getCategory().getName()));
    }

    /**
     * La otra pata de un traspaso: se guardan consecutivas (salida y luego entrada), con el mismo importe,
     * fecha y usuario, en cuentas distintas y con la categoría de traspaso contraria.
     */
    private Optional<Transaction> findTransferTwin(Transaction leg) {
        if (!isTransferLeg(leg) || leg.getId() == null) {
            return Optional.empty();
        }
        boolean isOut = com.smartspend.category.InternalCategories.TRANSFER_OUT.equals(leg.getCategory().getName());
        Long twinId = isOut ? leg.getId() + 1 : leg.getId() - 1;
        String twinCategory = isOut ? com.smartspend.category.InternalCategories.TRANSFER_IN : com.smartspend.category.InternalCategories.TRANSFER_OUT;
        return transactionRepository.findById(twinId).filter(t ->
            isTransferLeg(t)
            && twinCategory.equals(t.getCategory().getName())
            && t.getAmount() != null && t.getAmount().compareTo(leg.getAmount()) == 0
            && java.util.Objects.equals(t.getDate(), leg.getDate())
            && !t.getAccount().getId().equals(leg.getAccount().getId())
            && t.getAccount().getUser().getUserId().equals(leg.getAccount().getUser().getUserId()));
    }

    /** Saldo del bolsillo correspondiente: efectivo o banco */
    public static BigDecimal balanceOf(BankAccount account, boolean cash) {
        BigDecimal value = cash ? account.getCashBalance() : account.getCurrentBalance();
        return value != null ? value : BigDecimal.ZERO;
    }

    private static void applyBalanceImpact(Transaction t, BankAccount account, int sign) {
        BigDecimal amount = (t.getAmount() != null ? t.getAmount() : BigDecimal.ZERO).multiply(BigDecimal.valueOf(sign));
        BigDecimal bank = balanceOf(account, false);
        BigDecimal cash = balanceOf(account, true);

        if (t.getSpecialType() == SpecialTransactionType.CASH_WITHDRAWAL) {
            account.setCurrentBalance(bank.subtract(amount));
            account.setCashBalance(cash.add(amount));
            return;
        }
        if (t.getSpecialType() == SpecialTransactionType.CASH_DEPOSIT) {
            account.setCashBalance(cash.subtract(amount));
            account.setCurrentBalance(bank.add(amount));
            return;
        }

        BigDecimal delta = t.getType() == TransactionType.INCOME ? amount : amount.negate();
        if (t.isCash()) {
            account.setCashBalance(cash.add(delta));
        } else {
            account.setCurrentBalance(bank.add(delta));
        }
    }

    // ✅ Método auxiliar para calcular la próxima fecha de recurrencia
    private LocalDate calculateNextRecurrenceDate(LocalDate currentDate, Recurrence recurrenceType) {
        return switch (recurrenceType) {
            case DAILY -> currentDate.plusDays(1);
            case WEEKLY -> currentDate.plusWeeks(1);
            case MONTHLY -> currentDate.plusMonths(1);
            case YEARLY -> currentDate.plusYears(1);
            case NONE -> null; // Si no hay recurrencia, no hay próxima fecha
        };
    }

    @Transactional
    public void deleteAdjustmentAndRestoreDebt(Long adjustmentId, String email) {
        User user = userRepository.findByUserEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        
        Transaction adjustment = transactionRepository.findById(adjustmentId)
            .orElseThrow(() -> new RuntimeException("Adjustment transaction not found"));

        if (!Boolean.TRUE.equals(adjustment.getExcludeFromStats()) || adjustment.getType() != TransactionType.INCOME
                || adjustment.getSpecialType() != null) {
            throw new RuntimeException("This transaction is not a debt adjustment");
        }

        BankAccount account = adjustment.getAccount();
        if (!account.getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized");
        }

        // 1. Extraer nombre del deudor del título "Ajuste deuda: Nombre"
        String title = adjustment.getTitle();
        if (title.startsWith("Ajuste deuda: ")) {
            String debtorName = title.substring("Ajuste deuda: ".length());
            
            // 2. Buscar la deuda correspondiente en la misma cuenta
            debtRepository.findByTransaction_Account_IdAndNameAndAmountAndIsPaidTrue(
                account.getId(), debtorName, adjustment.getAmount()
            ).stream().findFirst().ifPresent(debt -> {
                // 3. Marcar como NO pagada (si hay varias deudas iguales, solo una)
                debt.setIsPaid(false);
                debtRepository.save(debt);
            });
        }

        // 4. Revertir balance y eliminar ajuste
        revertAccountBalance(adjustment, account);
        bankAccountRepository.save(account);
        transactionRepository.delete(adjustment);
    }


    @Transactional
    public TransferResponseDto createTransfers(TransferRequestDto request, String email) {
        User user = userRepository.findByUserEmail(email).orElseThrow(() -> new RuntimeException("User not found"));

        if (request.amount() == null || request.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Transfer amount must be greater than zero");
        }

        if (request.originAccountId() != null && request.originAccountId().equals(request.destinationAccountId())) {
            throw new RuntimeException("Origin and destination accounts must be different");
        }

        // Seguridad: primero se comprueba que las dos cuentas sean del usuario (misma respuesta si no existen),
        // y solo después el saldo; antes se podía averiguar el saldo de cuentas ajenas probando importes.
        BankAccount originAccount = bankAccountRepository.findByIdAndUser_UserId(request.originAccountId(), user.getUserId())
            .orElseThrow(() -> new RuntimeException("Unauthorized to transfer with these accounts"));
        BankAccount destinationAccount = bankAccountRepository.findByIdAndUser_UserId(request.destinationAccountId(), user.getUserId())
            .orElseThrow(() -> new RuntimeException("Unauthorized to transfer with these accounts"));

        if (originAccount.getCurrentBalance().compareTo(request.amount()) < 0) {
            throw new IllegalArgumentException("Operación denegada: Saldo insuficiente en la cuenta de origen.");
        }

        Category transferExpenseCategory = Optional
            .ofNullable(categoryRepository.findByName(TRANSFER_EXPENSE_CATEGORY_NAME))
            .orElseThrow(() -> new RuntimeException("Category not found: " + TRANSFER_EXPENSE_CATEGORY_NAME));

        Category transferIncomeCategory = Optional
            .ofNullable(categoryRepository.findByName(TRANSFER_INCOME_CATEGORY_NAME))
            .orElseThrow(() -> new RuntimeException("Category not found: " + TRANSFER_INCOME_CATEGORY_NAME));

        String transferLabel = request.title() != null ? request.title().trim() : "";
        if (transferLabel.isBlank()) {
            throw new IllegalArgumentException("El concepto del traspaso es obligatorio.");
        }

        String transferDescription = request.description() != null ? request.description().trim() : "";
        if (transferDescription.length() > 100) {
            throw new IllegalArgumentException("La descripción no puede superar 100 caracteres.");
        }

        
        // ✅ Lógica para recurrencia:
        boolean isRecurring = false;
        LocalDate nextRecurrenceDate = null;
        LocalDate transactionDate = request.date() != null ? request.date() : LocalDate.now();

        if (request.recurrence() != null && request.recurrence() != Recurrence.NONE) {
            isRecurring = true;
            nextRecurrenceDate = calculateNextRecurrenceDate(transactionDate, request.recurrence());
        }
        
        Transaction originTransaction = Transaction.builder()
            .title("Traspaso salida")
            .description(transferDescription.isBlank() ? transferLabel : transferDescription)
            .amount(request.amount())
            .date(request.date() != null ? request.date() : LocalDate.now())
            .type(TransactionType.EXPENSE)
            .recurrence(request.recurrence() != null ? request.recurrence() : Recurrence.NONE)
            .category(transferExpenseCategory)
            .account(originAccount)
            .beforeBalance(originAccount.getCurrentBalance())
            .isRecurringSeriesParent(isRecurring)
            .nextRecurrenceDate(nextRecurrenceDate)
            .effectiveAmount(request.amount())
            .excludeFromStats(true)
            .build();
        
        Transaction destinationTransaction = Transaction.builder()
            .title("Traspaso entrada")
            .description(transferDescription.isBlank() ? transferLabel : transferDescription)
            .amount(request.amount())
            .date(request.date() != null ? request.date() : LocalDate.now())
            .type(TransactionType.INCOME)
            .recurrence(request.recurrence() != null ? request.recurrence() : Recurrence.NONE)
            .category(transferIncomeCategory)
            .account(destinationAccount)
            .beforeBalance(destinationAccount.getCurrentBalance())
            .isRecurringSeriesParent(isRecurring)
            .nextRecurrenceDate(nextRecurrenceDate)
            .effectiveAmount(request.amount())
            .excludeFromStats(true)
            .build();


        upadateAccountBalance(originTransaction, originAccount);
        upadateAccountBalance(destinationTransaction, destinationAccount);

        bankAccountRepository.save(originAccount);
        bankAccountRepository.save(destinationAccount);

        Transaction savedOrigin = transactionRepository.save(originTransaction);
        Transaction savedDestination = transactionRepository.save(destinationTransaction);

        return new TransferResponseDto(
            savedOrigin.getId(),
            savedDestination.getId(),
            request.amount(),
            request.date() != null ? request.date() : LocalDate.now(),
            "Transferencia de cuenta " + originAccount.getAccountName() + " a " + destinationAccount.getAccountName() + " realizada con éxito"
        );
    }

    /**
     * Registra por adelantado el próximo cobro de una serie recurrente.
     * Genera el movimiento hijo con fecha de hoy (cuando realmente se paga), actualiza el saldo
     * y adelanta nextRecurrenceDate un periodo para que el scheduler no lo duplique.
     */
    @Transactional
    public TransactionResponseDto payRecurrenceEarly(Long transactionId, String userEmail) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));

        Transaction parent = transactionRepository.findById(transactionId)
            .orElseThrow(() -> new RuntimeException("Transaction not found"));

        if (!parent.getAccount().getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to pay this recurring transaction");
        }

        if (!Boolean.TRUE.equals(parent.getIsRecurringSeriesParent())
                || parent.getRecurrence() == null
                || parent.getRecurrence() == Recurrence.NONE
                || parent.getNextRecurrenceDate() == null) {
            throw new IllegalArgumentException("Este movimiento no es una serie recurrente activa.");
        }

        if (parent.getRecurrenceEndDate() != null
                && parent.getNextRecurrenceDate().isAfter(parent.getRecurrenceEndDate())) {
            throw new IllegalArgumentException("La recurrencia ya ha finalizado, no quedan cobros pendientes.");
        }

        if (isTransferLeg(parent)) {
            // Adelantar solo una pata movería dinero de una cuenta sin ingresarlo en la otra
            throw new IllegalArgumentException("Los traspasos recurrentes no se pueden adelantar.");
        }

        BankAccount account = parent.getAccount();
        LocalDate today = LocalDate.now();

        Transaction child = Transaction.builder()
            .title(parent.getTitle())
            .description(parent.getDescription())
            .amount(parent.getAmount())
            .date(today)
            .type(parent.getType())
            .recurrence(Recurrence.NONE)
            .isRecurringSeriesParent(false)
            .nextRecurrenceDate(null)
            .category(parent.getCategory())
            .account(account)
            .paidWithCash(parent.isCash())
            .effectiveAmount(parent.getEffectiveAmount())
            .beforeBalance(balanceOf(account, parent.isCash()))
            .parentTransaction(parent)
            .imageData(parent.getImageData())
            .imageName(parent.getImageName())
            .imageType(parent.getImageType())
            .excludeFromStats(Boolean.TRUE.equals(parent.getExcludeFromStats()))
            .build();

        upadateAccountBalance(child, account);
        bankAccountRepository.save(account);
        Transaction savedChild = transactionRepository.save(child);

        parent.setNextRecurrenceDate(calculateNextRecurrenceDate(parent.getNextRecurrenceDate(), parent.getRecurrence()));
        transactionRepository.save(parent);

        return transactionMapper.toResponseDto(savedChild);
    }

    @Transactional
    public String cancelRecurrence(Long transactionId, String userEmail) {
        User user = userRepository.findByUserEmail(userEmail)
            .orElseThrow(() -> new RuntimeException("User not found"));

        Transaction transaction = transactionRepository.findById(transactionId)
            .orElseThrow(() -> new RuntimeException("Transaction not found"));

        if (!transaction.getAccount().getUser().getUserId().equals(user.getUserId())) {
            throw new RuntimeException("Unauthorized to cancel this recurring transaction");
        }

        if (!Boolean.TRUE.equals(transaction.getIsRecurringSeriesParent())) {
            throw new RuntimeException("This transaction is not a recurring series parent");
        }

        // Borrado lógico: quitar flags de recurrencia
        transaction.setIsRecurringSeriesParent(false);
        transaction.setRecurrence(Recurrence.NONE);
        transaction.setNextRecurrenceDate(null);
        
        transactionRepository.save(transaction);

        return "Suscripción cancelada exitosamente. No se generarán más cobros.";
    }

}
