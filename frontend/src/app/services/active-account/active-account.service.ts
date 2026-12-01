import { Injectable, inject } from '@angular/core';
import { BehaviorSubject, Observable, defer } from 'rxjs';
import { BankAccount, BankAccountServiceService } from '../bankAccount/bank-account-service.service';

@Injectable({
  providedIn: 'root'
})
export class ActiveAccountService {

  private activeAccountSubject = new BehaviorSubject<BankAccount | null>(null);
  private readonly bankAccountService = inject(BankAccountServiceService);
  private restoring = false;

  /**
   * Al suscribirse se recupera la cuenta activa si aún no hay ninguna (p. ej. al recargar o entrar
   * directamente en Historial o Previsión sin pasar por el dashboard, que era quien la cargaba).
   */
  public activeAccount$ = defer(() => {
    this.restoreIfMissing();
    return this.activeAccountSubject.asObservable();
  });

  constructor() { }

  /** Carga las cuentas y selecciona la guardada (o la primera) si no hay cuenta activa */
  restoreIfMissing(): void {
    if (this.activeAccountSubject.value || this.restoring || !localStorage.getItem('authToken')) {
      return;
    }
    this.restoring = true;
    this.bankAccountService.getBankAccounts().subscribe({
      next: (accounts) => {
        this.restoring = false;
        if (this.activeAccountSubject.value || accounts.length === 0) return;
        const savedId = this.getSavedActiveAccountId();
        this.setActiveAccount(accounts.find(a => a.id === savedId) ?? accounts[0]);
      },
      error: () => this.restoring = false
    });
  }

  /**
   * Establece la cuenta activa
   */
  setActiveAccount(account: BankAccount | null): void {
    this.activeAccountSubject.next(account);
    
    // Guardar en localStorage para persistencia
    if (account) {
      localStorage.setItem('activeAccountId', account.id.toString());
    } else {
      localStorage.removeItem('activeAccountId');
    }
  }

  /**
   * Obtiene la cuenta activa actual
   */
  getActiveAccount(): BankAccount | null {
    return this.activeAccountSubject.value;
  }

  /**
   * Obtiene la cuenta activa actual (alias para compatibilidad)
   */
  getActiveAccountValue(): BankAccount | null {
    return this.activeAccountSubject.value;
  }

  /**
   * Obtiene el ID de la cuenta activa guardada en localStorage
   */
  getSavedActiveAccountId(): number | null {
    const savedId = localStorage.getItem('activeAccountId');
    return savedId ? parseInt(savedId, 10) : null;
  }

  /**
   * Limpia la cuenta activa
   */
  clearActiveAccount(): void {
    this.activeAccountSubject.next(null);
    localStorage.removeItem('activeAccountId');
  }
}