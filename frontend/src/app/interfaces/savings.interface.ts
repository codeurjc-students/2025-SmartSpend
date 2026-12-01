export interface SavingsMonth {
  year: number;
  /** 1-12 */
  month: number;
  income: number;
  expenses: number;
  /** income - expenses (puede ser negativo) */
  savings: number;
}

export interface SavingsOverview {
  year: number;
  month: number;
  income: number;
  expenses: number;
  savings: number;
  /** % del ingreso ahorrado; null si no hubo ingresos */
  savingsRate: number | null;
  /** Meta de ahorro mensual; null si no hay */
  goal: number | null;
  goalPercentage: number;
  /** 6 meses, del más antiguo al mes pedido */
  history: SavingsMonth[];
  accumulated: number;
}
