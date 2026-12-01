import { CommonModule } from '@angular/common';
import { Component, EventEmitter, HostListener, Input, OnChanges, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { BankAccount, BankAccountServiceService } from '../../services/bankAccount/bank-account-service.service';

export type CashActionMode = 'withdraw' | 'deposit' | 'adjust';

/**
 * Modal de operaciones de efectivo de una cuenta:
 * retirar del cajero, ingresar efectivo en el banco y cuadrar saldo (banco o efectivo).
 * Ninguna cuenta como ingreso ni gasto en las estadísticas.
 */
@Component({
  selector: 'app-cash-actions-modal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './cash-actions-modal.component.html',
  styleUrl: './cash-actions-modal.component.css'
})
export class CashActionsModalComponent implements OnChanges {
  @Input({ required: true }) account!: BankAccount;
  @Input({ required: true }) mode!: CashActionMode;
  @Output() done = new EventEmitter<void>();
  @Output() closed = new EventEmitter<void>();

  amount: number | null = null;
  adjustTarget: 'BANK' | 'CASH' = 'CASH';
  newBalance: number | null = null;
  saving = false;
  error: string | null = null;

  constructor(private readonly bankAccountService: BankAccountServiceService) {}

  ngOnChanges(): void {
    this.amount = null;
    this.error = null;
    this.adjustTarget = 'CASH';
    this.newBalance = this.currentFor('CASH');
  }

  get title(): string {
    switch (this.mode) {
      case 'withdraw': return 'Sacar efectivo (banco → efectivo)';
      case 'deposit': return 'Ingresar en el banco (efectivo → banco)';
      default: return 'Corregir saldo';
    }
  }

  get bank(): number { return Number(this.account?.currentBalance ?? 0); }
  get cash(): number { return Number(this.account?.cashBalance ?? 0); }

  currentFor(target: 'BANK' | 'CASH'): number {
    return target === 'BANK' ? this.bank : this.cash;
  }

  setTarget(target: 'BANK' | 'CASH'): void {
    this.adjustTarget = target;
    this.newBalance = this.currentFor(target);
    this.error = null;
  }

  /** Vista previa de cómo quedarán los saldos */
  get preview(): { bank: number; cash: number } | null {
    if (this.mode === 'adjust') {
      if (this.newBalance === null || this.newBalance === undefined || isNaN(Number(this.newBalance))) return null;
      return this.adjustTarget === 'BANK'
        ? { bank: Number(this.newBalance), cash: this.cash }
        : { bank: this.bank, cash: Number(this.newBalance) };
    }
    const a = Number(this.amount);
    if (!(a > 0)) return null;
    return this.mode === 'withdraw'
      ? { bank: this.bank - a, cash: this.cash + a }
      : { bank: this.bank + a, cash: this.cash - a };
  }

  get adjustDiff(): number {
    return Number(this.newBalance ?? 0) - this.currentFor(this.adjustTarget);
  }

  @HostListener('document:keydown.escape')
  close(): void {
    if (this.saving) return;
    this.closed.emit();
  }

  submit(): void {
    if (this.saving) return;
    this.error = null;

    let request$;
    if (this.mode === 'adjust') {
      if (this.newBalance === null || isNaN(Number(this.newBalance))) {
        this.error = 'Introduce el saldo real.';
        return;
      }
      if (Math.abs(this.adjustDiff) < 0.005) {
        this.error = 'El saldo ya es ese: no hay nada que cuadrar.';
        return;
      }
      request$ = this.bankAccountService.adjustBalance(this.account.id, {
        target: this.adjustTarget,
        newBalance: Math.round(Number(this.newBalance) * 100) / 100
      });
    } else {
      const amount = Number(this.amount);
      if (!(amount > 0)) {
        this.error = 'Introduce un importe mayor que 0.';
        return;
      }
      if (this.mode === 'withdraw' && amount > this.bank) {
        this.error = `No hay saldo suficiente en el banco (${this.bank.toFixed(2)} €).`;
        return;
      }
      if (this.mode === 'deposit' && amount > this.cash) {
        this.error = `No tienes tanto efectivo (${Math.max(this.cash, 0).toFixed(2)} €).`;
        return;
      }
      const op = { amount: Math.round(amount * 100) / 100 };
      request$ = this.mode === 'withdraw'
        ? this.bankAccountService.withdrawCash(this.account.id, op)
        : this.bankAccountService.depositCash(this.account.id, op);
    }

    this.saving = true;
    request$.subscribe({
      next: () => {
        this.saving = false;
        this.done.emit();
      },
      error: (err) => {
        this.saving = false;
        this.error = err?.error?.message || 'No se pudo completar la operación.';
      }
    });
  }
}
