package com.smartspend.bankAccount;

import java.util.Map;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;

import com.smartspend.bankAccount.dtos.BalanceAdjustmentDto;
import com.smartspend.bankAccount.dtos.CashOperationDto;
import com.smartspend.transaction.dtos.TransactionResponseDto;

import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;

import org.springframework.security.core.Authentication;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.smartspend.bankAccount.dtos.CreateBankAccountDTO;


@RestController
@RequestMapping("/api/v1/accounts")
public class BankAccountController {

    @Autowired
    BankAccountService bankAccountService;

    @Autowired
    CashService cashService;

    /** Retirar efectivo del cajero: banco -, efectivo + (no cuenta como gasto) */
    @PostMapping("/{accountId}/cash/withdraw")
    public ResponseEntity<TransactionResponseDto> withdrawCash(@PathVariable Long accountId,
                                                               @Valid @RequestBody CashOperationDto request,
                                                               Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashService.withdraw(authentication.getName(), accountId, request));
    }

    /** Ingresar efectivo en el banco: efectivo -, banco + (no cuenta como ingreso) */
    @PostMapping("/{accountId}/cash/deposit")
    public ResponseEntity<TransactionResponseDto> depositCash(@PathVariable Long accountId,
                                                              @Valid @RequestBody CashOperationDto request,
                                                              Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashService.deposit(authentication.getName(), accountId, request));
    }

    /** Cuadrar el saldo del banco o del efectivo a su valor real (no cuenta en estadísticas) */
    @PostMapping("/{accountId}/adjust")
    public ResponseEntity<TransactionResponseDto> adjustBalance(@PathVariable Long accountId,
                                                                @Valid @RequestBody BalanceAdjustmentDto request,
                                                                Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(cashService.adjust(authentication.getName(), accountId, request));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
            .findFirst().map(e -> e.getDefaultMessage()).orElse("Datos no válidos");
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(EntityNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
    }

    @GetMapping
    public ResponseEntity<List<BankAccount>> getBankAccounts(Authentication authentication) {

        String email = authentication.getName();

        List<BankAccount> accounts = bankAccountService.getUserBankAccountsByEmail(email);
        return ResponseEntity.ok(accounts);
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<BankAccount> getBankAccountById(@PathVariable Long accountId, Authentication authentication) {

        String email = authentication.getName();

        BankAccount accountDetails = bankAccountService.getBankAccountByIdAndEmail(accountId, email);
        

        return ResponseEntity.ok(accountDetails);
    }



    @PostMapping
    public ResponseEntity<BankAccount> createBankAccount(@RequestBody CreateBankAccountDTO bankAccountDto, Authentication authentication) {

        String email = authentication.getName();

        BankAccount newAccount = bankAccountService.createBankAccount(bankAccountDto, email);

        return ResponseEntity.status(HttpStatus.CREATED).body(newAccount);
        // return ResponseEntity.ok(newAccount); 
    }


    @DeleteMapping("/{accountId}")
    public ResponseEntity<Void> deleteBankAccount(@PathVariable Long accountId, Authentication authentication)
    {
        String email = authentication.getName();

        BankAccount accountToDelete = bankAccountService.getBankAccountByIdAndEmail(accountId, email);

        bankAccountService.deleteBankAccount(accountToDelete);

        return ResponseEntity.noContent().build();
    }


}
