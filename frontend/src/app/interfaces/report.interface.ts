/** Datos del informe PDF (GET /api/v1/report). Importes en euros. */
export interface FinancialReport {
  userName: string;
  year: number;
  /** 1-12, o null en el informe anual */
  month: number | null;
  dateFrom: string;
  dateTo: string;
  generatedAt: string;
  /** null = todas las cuentas */
  accountId: number | null;
  scopeLabel: string;
  accountNames: string[];
  currentBalance: number;
  currentCash: number;
  income: number;
  expenses: number;
  net: number;
  savingsRate: number | null;
  expenseCategories: ReportCategoryLine[];
  incomeCategories: ReportCategoryLine[];
  /** Semanas del mes o meses del año */
  breakdown: ReportPeriodLine[];
  budgets: ReportBudgetLine[];
  topExpenses: ReportTransactionLine[];
  transactions: ReportTransactionLine[];
}

export interface ReportCategoryLine {
  name: string;
  color: string | null;
  amount: number;
  percentage: number;
}

export interface ReportPeriodLine {
  label: string;
  income: number;
  expenses: number;
  net: number;
}

export interface ReportBudgetLine {
  name: string;
  amount: number;
  spent: number;
  percentage: number;
  status: 'OK' | 'WARNING' | 'EXCEEDED';
}

export interface ReportTransactionLine {
  date: string;
  title: string;
  category: string;
  categoryColor: string | null;
  account: string;
  type: 'INCOME' | 'EXPENSE';
  amount: number;
  /** Pagado/cobrado en efectivo */
  cash: boolean;
}
