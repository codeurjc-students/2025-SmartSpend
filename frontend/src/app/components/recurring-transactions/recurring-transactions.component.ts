import { CommonModule, formatDate } from '@angular/common';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { Subject, takeUntil } from 'rxjs';

import { RecurringTreeParent } from '../../interfaces/recurring-tree.interface';
import { ActiveAccountService } from '../../services/active-account/active-account.service';
import { TransactionService } from '../../services/transaction/transaction.service';
import { ConfirmDialogService } from '../../services/confirm-dialog/confirm-dialog.service';

@Component({
  selector: 'app-recurring-transactions',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './recurring-transactions.component.html',
  styleUrl: './recurring-transactions.component.css'
})
export class RecurringTransactionsComponent implements OnInit, OnDestroy {
  recurringParents: RecurringTreeParent[] = [];
  loading = true;
  error: string | null = null;
  cancellingId: number | null = null;
  cancelError: string | null = null;
  payingId: number | null = null;
  successMessage: string | null = null;
  private currentAccountId: number | null = null;

  private readonly destroy$ = new Subject<void>();

  constructor(
    private readonly transactionService: TransactionService,
    private readonly activeAccountService: ActiveAccountService,
    private readonly confirmDialog: ConfirmDialogService
  ) {}

  ngOnInit(): void {
    this.activeAccountService.activeAccount$
      .pipe(takeUntil(this.destroy$))
      .subscribe((activeAccount) => {
        const accountId = activeAccount?.id ?? this.activeAccountService.getSavedActiveAccountId();

        if (!accountId) {
          this.loading = false;
          this.recurringParents = [];
          this.error = 'Selecciona una cuenta para ver los gastos recurrentes.';
          return;
        }

        this.currentAccountId = accountId;
        this.loadRecurringTree(accountId);
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  getRecurrenceLabel(recurrence: RecurringTreeParent['recurrence']): string {
    const labels: Record<RecurringTreeParent['recurrence'], string> = {
      NONE: 'Sin recurrencia',
      DAILY: 'Diaria',
      WEEKLY: 'Semanal',
      MONTHLY: 'Mensual',
      YEARLY: 'Anual'
    };

    return labels[recurrence] ?? recurrence;
  }

  private loadRecurringTree(accountId: number): void {
    this.loading = true;
    this.error = null;

    this.transactionService.getRecurringTree(accountId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (data) => {
          this.recurringParents = data;
          this.loading = false;
        },
        error: (err) => {
          this.error = err?.error?.message || 'No se pudo cargar el árbol de recurrentes.';
          this.recurringParents = [];
          this.loading = false;
        }
      });
  }

  /** El cobro aún no ha llegado: se puede adelantar */
  canPayEarly(parent: RecurringTreeParent): boolean {
    return !!parent.nextRecurrenceDate;
  }

  async payEarly(parent: RecurringTreeParent): Promise<void> {
    if (!parent.nextRecurrenceDate || this.payingId) return;
    const due = formatDate(parent.nextRecurrenceDate, 'dd/MM/yyyy', 'es-ES');
    const amount = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' }).format(Number(parent.amount ?? 0));
    const confirmed = await this.confirmDialog.confirm({
      title: 'Adelantar cobro',
      message: `El cobro de "${parent.title}" previsto para el ${due} se registrará hoy y se descontará del saldo. El siguiente cobro pasará al próximo periodo.`,
      highlight: amount,
      confirmText: 'Marcar pagado',
      tone: 'success'
    });
    if (!confirmed) return;

    this.payingId = parent.id;
    this.cancelError = null;
    this.successMessage = null;

    this.transactionService.payRecurrenceEarly(parent.id)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: () => {
          this.payingId = null;
          this.successMessage = `Cobro de "${parent.title}" registrado como pagado.`;
          setTimeout(() => this.successMessage = null, 3500);
          if (this.currentAccountId) this.loadRecurringTree(this.currentAccountId);
        },
        error: (err) => {
          this.payingId = null;
          this.cancelError = err?.error?.message || 'No se pudo registrar el pago adelantado.';
        }
      });
  }

  async cancelRecurrence(parentId: number): Promise<void> {
    const parent = this.recurringParents.find(p => p.id === parentId);
    const confirmed = await this.confirmDialog.confirm({
      title: 'Cancelar suscripción',
      message: `${parent ? `"${parent.title}" dejará` : 'Dejará'} de generar cobros automáticos. Los cobros ya registrados se mantienen.`,
      confirmText: 'Cancelar suscripción',
      cancelText: 'Volver',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.cancellingId = parentId;
    this.cancelError = null;

    this.transactionService.cancelRecurrence(parentId)
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: (response) => {
          this.recurringParents = this.recurringParents.filter(p => p.id !== parentId);
          this.cancellingId = null;
        },
        error: (err) => {
          this.cancelError = err?.error?.message || 'Error al cancelar la suscripción.';
          this.cancellingId = null;
        }
      });
  }
}
