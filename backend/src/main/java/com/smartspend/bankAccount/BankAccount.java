package com.smartspend.bankAccount;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.smartspend.transaction.Transaction;
import com.smartspend.user.User;
import com.fasterxml.jackson.annotation.JsonBackReference;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "bankAccounts")
@Builder
@AllArgsConstructor 
@Getter @Setter
public class BankAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private String accountName;

    @Column(nullable = false)
    private BigDecimal currentBalance;

    /** Efectivo asociado a esta cuenta (lo retirado del cajero, cobros en mano...). Puede ser negativo. */
    @Column(name = "cash_balance", nullable = false)
    @Builder.Default
    private BigDecimal cashBalance = BigDecimal.ZERO;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "account", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonBackReference
    private List<Transaction> accountTransactions;

    public BankAccount() {
        this.cashBalance = BigDecimal.ZERO;
    }
    
    public BankAccount(User user, String name, BigDecimal initialBalance) {
        this.user = user;
        this.accountName = name;
        this.currentBalance = initialBalance;
        this.cashBalance = BigDecimal.ZERO;
    }

    /** Los constructores escritos a mano no aplican @Builder.Default */
    @jakarta.persistence.PrePersist
    @jakarta.persistence.PreUpdate
    void ensureCashBalance() {
        if (cashBalance == null) {
            cashBalance = BigDecimal.ZERO;
        }
    }
}
