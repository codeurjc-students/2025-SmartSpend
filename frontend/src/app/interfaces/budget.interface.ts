export type BudgetStatusLevel = 'OK' | 'WARNING' | 'EXCEEDED';

export interface BudgetStatus {
  id: number;
  /** null en el presupuesto total del mes */
  categoryId: number | null;
  categoryName: string | null;
  categoryColor: string | null;
  categoryIcon: string | null;
  amount: number;
  spent: number;
  remaining: number;
  percentage: number;
  status: BudgetStatusLevel;
}

export interface BudgetOverview {
  year: number;
  month: number;
  daysInMonth: number;
  daysElapsed: number;
  /** Gasto total del mes (todas las categorías y cuentas, sin traspasos) */
  totalSpent: number;
  total: BudgetStatus | null;
  categories: BudgetStatus[];
}

export interface BudgetRequest {
  /** null = presupuesto total del mes (solo al crear) */
  categoryId: number | null;
  amount: number;
}
