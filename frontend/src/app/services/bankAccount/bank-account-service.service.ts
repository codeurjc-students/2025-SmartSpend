import { Injectable } from '@angular/core';
import { environment } from '../../environments/environment';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';


export interface BankAccount {
  id: number;
  accountName: string; // Cambiar de 'name' a 'accountName'
  currentBalance: number; // Cambiar de 'balance' a 'currentBalance'
  /** Efectivo asociado a la cuenta (retiradas de cajero, cobros en mano). Puede ser negativo */
  cashBalance: number;
  createdAt?: string; // Añadir campo de fecha
  accountTransactions?: any[]; // Usar any[] para evitar conflictos
}

export interface CreateBankAccount {
  accountName: string; // Cambiar String a string
  initialBalance: number;
  /** Efectivo que se tiene ahora (opcional, 0 por defecto) */
  initialCash?: number;
}

export interface CashOperation {
  amount: number;
  /** YYYY-MM-DD; hoy por defecto */
  date?: string;
}

export interface BalanceAdjustment {
  target: 'BANK' | 'CASH';
  newBalance: number;
}


@Injectable({
  providedIn: 'root'
})


export class BankAccountServiceService {

  private apiUrl = environment.apiUrl 

  constructor(private http: HttpClient) { }

  getBankAccounts(): Observable<BankAccount[]>{
    return this.http.get<BankAccount[]>(`${this.apiUrl}/accounts`);
  }

  getBankAccount(accountId: number): Observable<BankAccount>{
    return this.http.get<BankAccount>(`${this.apiUrl}/accounts/${accountId}`);
  }

  createBankAccount(create: CreateBankAccount): Observable<BankAccount>{
    
    return this.http.post<BankAccount>(`${this.apiUrl}/accounts`, create);
  }

  /** Retirar efectivo del cajero: banco -, efectivo + (no cuenta como gasto) */
  withdrawCash(accountId: number, op: CashOperation): Observable<unknown> {
    return this.http.post(`${this.apiUrl}/accounts/${accountId}/cash/withdraw`, op);
  }

  /** Ingresar efectivo en el banco: efectivo -, banco + (no cuenta como ingreso) */
  depositCash(accountId: number, op: CashOperation): Observable<unknown> {
    return this.http.post(`${this.apiUrl}/accounts/${accountId}/cash/deposit`, op);
  }

  /** Cuadrar el saldo del banco o del efectivo (ajuste fuera de estadísticas) */
  adjustBalance(accountId: number, adjustment: BalanceAdjustment): Observable<unknown> {
    return this.http.post(`${this.apiUrl}/accounts/${accountId}/adjust`, adjustment);
  }

  deleteBankAccount(accountId: number): Observable<void>{
    return this.http.delete<void>(`${this.apiUrl}/accounts/${accountId}`);
  }

















}
