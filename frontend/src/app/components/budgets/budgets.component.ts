import { CommonModule } from '@angular/common';
import { Component, HostListener, OnDestroy, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, Subject, forkJoin, takeUntil } from 'rxjs';

import { BudgetOverview, BudgetStatus } from '../../interfaces/budget.interface';
import { Category } from '../../interfaces/category.interface';
import { BudgetService } from '../../services/budget/budget.service';
import { SavingsService } from '../../services/savings/savings.service';
import { SavingsMonth, SavingsOverview } from '../../interfaces/savings.interface';
import { CategoryService } from '../../services/category/category.service';
import { ConfirmDialogService } from '../../services/confirm-dialog/confirm-dialog.service';

type EditorMode = 'create-category' | 'create-total' | 'edit' | 'savings-goal';

interface BudgetEditor {
  mode: EditorMode;
  budget?: BudgetStatus;
  categoryId: number | null;
  amount: number | null;
  saving: boolean;
  error: string | null;
}

@Component({
  selector: 'app-budgets',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './budgets.component.html',
  styleUrl: './budgets.component.css'
})
export class BudgetsComponent implements OnInit, OnDestroy {
  overview: BudgetOverview | null = null;
  savings: SavingsOverview | null = null;
  expenseCategories: Category[] = [];
  loading = true;
  error: string | null = null;

  /** Mes mostrado (month 1-12) */
  year: number;
  month: number;

  editor: BudgetEditor | null = null;

  private readonly destroy$ = new Subject<void>();
  private readonly today = new Date();

  constructor(
    private readonly budgetService: BudgetService,
    private readonly savingsService: SavingsService,
    private readonly categoryService: CategoryService,
    private readonly confirmDialog: ConfirmDialogService
  ) {
    this.year = this.today.getFullYear();
    this.month = this.today.getMonth() + 1;
  }

  ngOnInit(): void {
    this.loading = true;
    forkJoin({
      overview: this.budgetService.getOverview(this.year, this.month),
      savings: this.savingsService.getOverview(this.year, this.month),
      categories: this.categoryService.getCategoriesForType('EXPENSE')
    })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: ({ overview, savings, categories }) => {
          this.overview = overview;
          this.savings = savings;
          this.expenseCategories = categories;
          this.loading = false;
        },
        error: (err) => {
          this.error = err?.error?.message || 'No se pudieron cargar los presupuestos.';
          this.loading = false;
        }
      });
  }

  ngOnDestroy(): void {
    this.destroy$.next();
    this.destroy$.complete();
  }

  // ---------------------------------------------------------------- mes

  get monthLabel(): string {
    const label = new Date(this.year, this.month - 1, 1)
      .toLocaleDateString('es-ES', { month: 'long', year: 'numeric' });
    return label.charAt(0).toUpperCase() + label.slice(1);
  }

  get isCurrentMonth(): boolean {
    return this.year === this.today.getFullYear() && this.month === this.today.getMonth() + 1;
  }

  changeMonth(delta: number): void {
    const d = new Date(this.year, this.month - 1 + delta, 1);
    this.year = d.getFullYear();
    this.month = d.getMonth() + 1;
    this.reload();
  }

  goToCurrentMonth(): void {
    this.year = this.today.getFullYear();
    this.month = this.today.getMonth() + 1;
    this.reload();
  }

  reload(): void {
    forkJoin({
      overview: this.budgetService.getOverview(this.year, this.month),
      savings: this.savingsService.getOverview(this.year, this.month)
    })
      .pipe(takeUntil(this.destroy$))
      .subscribe({
        next: ({ overview, savings }) => {
          this.overview = overview;
          this.savings = savings;
          this.error = null;
        },
        error: (err) => this.error = err?.error?.message || 'No se pudieron cargar los presupuestos.'
      });
  }

  // ---------------------------------------------------------------- datos derivados

  /** Categorías de gasto que todavía no tienen presupuesto */
  get availableCategories(): Category[] {
    const used = new Set(this.overview?.categories.map(b => b.categoryId) ?? []);
    return this.expenseCategories.filter(c => !used.has(c.id));
  }

  get categoriesBudgeted(): number {
    return this.overview?.categories.reduce((sum, b) => sum + Number(b.amount), 0) ?? 0;
  }

  get categoriesSpent(): number {
    return this.overview?.categories.reduce((sum, b) => sum + Number(b.spent), 0) ?? 0;
  }

  get alertCount(): number {
    return this.overview?.categories.filter(b => b.status !== 'OK').length ?? 0;
  }

  get daysLeft(): number {
    if (!this.overview) return 0;
    // Incluye el día de hoy
    return Math.max(this.overview.daysInMonth - this.overview.daysElapsed + 1, 0);
  }

  /** Lo que se puede gastar al día para no pasarse del total (solo mes actual) */
  get dailyAllowance(): number | null {
    const total = this.overview?.total;
    if (!total || !this.isCurrentMonth || this.daysLeft === 0) return null;
    return Math.max(Number(total.remaining), 0) / this.daysLeft;
  }

  barWidth(b: BudgetStatus): number {
    return Math.min(b.percentage, 100);
  }

  statusLabel(b: BudgetStatus): string {
    switch (b.status) {
      case 'EXCEEDED': return 'Superado';
      case 'WARNING': return 'Cerca del límite';
      default: return 'En orden';
    }
  }

  // ---------------------------------------------------------------- ahorro

  /** Altura de cada barra del histórico relativa al mayor valor absoluto (0-100) */
  historyBarHeight(m: SavingsMonth): number {
    const max = Math.max(...(this.savings?.history.map(h => Math.abs(Number(h.savings))) ?? [0]), 1);
    return Math.max(Math.round((Math.abs(Number(m.savings)) / max) * 100), Number(m.savings) === 0 ? 0 : 4);
  }

  /** Hay algún mes con ahorro negativo: el gráfico necesita mitad inferior */
  get historyHasNegative(): boolean {
    return this.savings?.history.some(h => Number(h.savings) < 0) ?? false;
  }

  get historyHasPositive(): boolean {
    return this.savings?.history.some(h => Number(h.savings) > 0) ?? false;
  }

  monthShort(m: SavingsMonth): string {
    return new Date(m.year, m.month - 1, 1).toLocaleDateString('es-ES', { month: 'short' }).replace('.', '');
  }

  isSelectedMonth(m: SavingsMonth): boolean {
    return m.year === this.year && m.month === this.month;
  }

  historyLabel(m: SavingsMonth): string {
    const eur = (n: number) => new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR' }).format(Number(n));
    const name = new Date(m.year, m.month - 1, 1).toLocaleDateString('es-ES', { month: 'long', year: 'numeric' });
    return `${name}: ahorro ${eur(m.savings)} (ingresos ${eur(m.income)}, gastos ${eur(m.expenses)})`;
  }

  goalBarWidth(): number {
    return Math.min(this.savings?.goalPercentage ?? 0, 100);
  }

  openGoalEditor(): void {
    this.editor = {
      mode: 'savings-goal',
      categoryId: null,
      amount: this.savings?.goal != null ? Number(this.savings.goal) : null,
      saving: false,
      error: null
    };
  }

  async removeGoal(): Promise<void> {
    const confirmed = await this.confirmDialog.confirm({
      title: 'Quitar meta de ahorro',
      message: 'Dejarás de ver el progreso hacia tu meta. Tu ahorro se seguirá calculando igual.',
      confirmText: 'Quitar meta',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.savingsService.removeGoal().pipe(takeUntil(this.destroy$)).subscribe({
      next: () => this.reload(),
      error: (err) => this.confirmDialog.alert({
        title: 'No se pudo quitar la meta',
        message: err?.error?.message || 'Inténtalo de nuevo en unos segundos.'
      })
    });
  }

  abs(value: number): number {
    return Math.abs(Number(value));
  }

  trackById(_: number, b: BudgetStatus): number {
    return b.id;
  }

  // ---------------------------------------------------------------- editor

  openCreateCategory(): void {
    const first = this.availableCategories[0];
    this.editor = {
      mode: 'create-category',
      categoryId: first?.id ?? null,
      amount: null,
      saving: false,
      error: null
    };
  }

  openCreateTotal(): void {
    this.editor = { mode: 'create-total', categoryId: null, amount: null, saving: false, error: null };
  }

  openEdit(budget: BudgetStatus): void {
    this.editor = {
      mode: 'edit',
      budget,
      categoryId: budget.categoryId,
      amount: Number(budget.amount),
      saving: false,
      error: null
    };
  }

  closeEditor(): void {
    if (this.editor?.saving) return;
    this.editor = null;
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.closeEditor();
  }

  get editorTitle(): string {
    if (!this.editor) return '';
    if (this.editor.mode === 'savings-goal') return 'Meta de ahorro mensual';
    if (this.editor.mode === 'create-total') return 'Límite total mensual';
    if (this.editor.mode === 'create-category') return 'Nuevo presupuesto';
    return this.editor.budget?.categoryName
      ? `Editar ${this.editor.budget.categoryName}`
      : 'Editar límite total mensual';
  }

  saveEditor(): void {
    const ed = this.editor;
    if (!ed || ed.saving) return;

    const amount = Number(ed.amount);
    if (!ed.amount || !(amount > 0)) {
      ed.error = 'Introduce un importe mayor que 0.';
      return;
    }
    if (ed.mode === 'create-category' && !ed.categoryId) {
      ed.error = 'Selecciona una categoría.';
      return;
    }

    ed.saving = true;
    ed.error = null;

    const request$: Observable<unknown> = ed.mode === 'savings-goal'
      ? this.savingsService.setGoal(amount)
      : ed.mode === 'edit'
        ? this.budgetService.update(ed.budget!.id, amount)
        : this.budgetService.create({
            categoryId: ed.mode === 'create-total' ? null : Number(ed.categoryId),
            amount
          });

    request$.pipe(takeUntil(this.destroy$)).subscribe({
      next: () => {
        this.editor = null;
        this.reload();
      },
      error: (err) => {
        ed.saving = false;
        ed.error = err?.error?.message || (ed.mode === 'savings-goal' ? 'No se pudo guardar la meta.' : 'No se pudo guardar el presupuesto.');
      }
    });
  }

  async remove(budget: BudgetStatus): Promise<void> {
    const name = budget.categoryName ? `el presupuesto de ${budget.categoryName}` : 'el límite total mensual';
    const confirmed = await this.confirmDialog.confirm({
      title: 'Eliminar presupuesto',
      message: `Se eliminará ${name}. Tus gastos no se modifican.`,
      confirmText: 'Eliminar',
      tone: 'danger'
    });
    if (!confirmed) return;

    this.budgetService.delete(budget.id).pipe(takeUntil(this.destroy$)).subscribe({
      next: () => this.reload(),
      error: (err) => this.confirmDialog.alert({
        title: 'No se pudo eliminar',
        message: err?.error?.message || 'Inténtalo de nuevo en unos segundos.'
      })
    });
  }
}
