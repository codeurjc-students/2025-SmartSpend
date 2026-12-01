import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output } from '@angular/core';
import { Router } from '@angular/router';

import type { Transaction } from '../../../interfaces/transaction.interface';
import { TransactionService } from '../../../services/transaction/transaction.service';
import { ConfirmDialogService } from '../../../services/confirm-dialog/confirm-dialog.service';

@Component({
  selector: 'app-fixed-expenses-card',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './fixed-expenses-card.component.html',
  styleUrl: './fixed-expenses-card.component.scss'
})
export class FixedExpensesCardComponent {
  @Input({ required: true }) fixedExpenses: Transaction[] = [];
  /** Se emite cuando un gasto fijo se marca como pagado para que el padre recargue la previsión */
  @Output() expensePaid = new EventEmitter<Transaction>();

  payingId: number | null = null;

  constructor(
    private readonly router: Router,
    private readonly transactionService: TransactionService,
    private readonly confirmDialog: ConfirmDialogService
  ) {}

  async payEarly(tx: Transaction, event: Event): Promise<void> {
    event.stopPropagation();
    if (!tx.id || this.payingId) return;
    const confirmed = await this.confirmDialog.confirm({
      title: 'Marcar como pagado',
      message: `Se registrará hoy el pago de "${tx.title}" y se descontará del saldo de la cuenta. El siguiente cobro pasará al próximo periodo.`,
      highlight: new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' }).format(Number(tx.amount ?? 0)),
      confirmText: 'Marcar pagado',
      tone: 'success'
    });
    if (!confirmed) return;

    this.payingId = tx.id;
    this.transactionService.payRecurrenceEarly(tx.id).subscribe({
      next: () => {
        this.payingId = null;
        this.expensePaid.emit(tx);
      },
      error: (err) => {
        this.payingId = null;
        this.confirmDialog.alert({ title: 'No se pudo registrar el pago', message: err?.error?.message || 'Inténtalo de nuevo en unos segundos.' });
      }
    });
  }

  get totalFixedExpenses(): number {
    return this.fixedExpenses.reduce((total, tx) => total + Number(tx.amount ?? 0), 0);
  }

  isPaidThisMonth(tx: Transaction): boolean {
    if (!tx.nextRecurrenceDate) return false;
    const next = new Date(tx.nextRecurrenceDate + 'T00:00:00');
    const now = new Date();
    // Si nextRecurrenceDate ya pasó al mes siguiente, el scheduler ya generó el hijo este mes
    return next.getFullYear() > now.getFullYear() ||
           (next.getFullYear() === now.getFullYear() && next.getMonth() > now.getMonth());
  }

  /**
   * Devuelve la fecha de la ocurrencia de este mes:
   * - Si ya está pagado, calcula la fecha en el mes actual con el mismo día que nextRecurrenceDate
   * - Si está pendiente, devuelve nextRecurrenceDate directamente
   */
  getOccurrenceDateThisMonth(tx: Transaction): Date {
    if (!tx.nextRecurrenceDate) return new Date(tx.date);
    const next = new Date(tx.nextRecurrenceDate + 'T00:00:00');
    if (this.isPaidThisMonth(tx)) {
      const now = new Date();
      return new Date(now.getFullYear(), now.getMonth(), next.getDate());
    }
    return next;
  }

  trackByTransactionId(index: number, tx: Transaction): number {
    return tx.id ?? index;
  }

  openTransactionDetail(transactionId: number): void {
    this.router.navigate(['/transaction', transactionId]);
  }
}
