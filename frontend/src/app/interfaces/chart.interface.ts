export interface PieChartDto {
  labels: string[];
  data: number[];
  backgroundColors: string[] | null;
  totalAmount: number;
}

export interface BarLineChartDto {
  labels: string[];
  data: number[];
}

// Nueva interfaz para gráficos comparativos
export interface ComparisonChartDto {
  labels: string[];
  incomes: number[];
  expenses: number[];
}

// Nueva interfaz para gráficos timeline (evolución temporal)
export interface TimelineChartDto {
  labels: string[];
  balanceData: number[];
  incomesData: number[];
  expensesData: number[];
}

export enum TransactionType {
  INCOME = 'INCOME',
  EXPENSE = 'EXPENSE'
}
/** Visión global de todas las cuentas en un mes (month 1-12) o año (month null) */
export interface GlobalOverview {
  year: number;
  month: number | null;
  /** Saldo actual sumando cuentas (no depende del período) */
  totalBalance: number;
  /** Efectivo de todas las cuentas (aparte del banco) */
  totalCash: number;
  income: number;
  expenses: number;
  net: number;
  accounts: GlobalAccountSummary[];
  topCategories: GlobalCategorySummary[];
}

export interface GlobalAccountSummary {
  id: number;
  name: string;
  balance: number;
  cashBalance: number;
  income: number;
  expenses: number;
  net: number;
  /** % del gasto total del período */
  expenseShare: number;
}

export interface GlobalCategorySummary {
  id: number;
  name: string;
  color: string;
  icon: string;
  amount: number;
  /** % del gasto total del período */
  percentage: number;
}
