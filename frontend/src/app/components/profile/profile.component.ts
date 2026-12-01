import { CurrencyPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Component, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { BankAccount, BankAccountServiceService } from '../../services/bankAccount/bank-account-service.service';
import { AuthService } from '../../services/auth/auth.service';
import { jwtDecode } from 'jwt-decode';
import { Router } from '@angular/router';
import { AccountFormComponent } from '../account-form/account-form.component';
import { ActiveAccountService } from '../../services/active-account/active-account.service';

interface UserInfo {
  sub?: string; // email del usuario
  exp?: number;
  iat?: number;
  [key: string]: any; // Para otros campos que puedan existir
}

@Component({
  selector: 'app-profile',
  standalone: true,
  imports: [AccountFormComponent, CurrencyPipe, FormsModule],
  templateUrl: './profile.component.html',
  styleUrl: './profile.component.css'
})
export class ProfileComponent implements OnInit {

  userInfo: UserInfo | null = null;
  bankAccounts: BankAccount[] = [];
  defaultAccount: BankAccount | null = null;
  memberSince: string = '';
  isLoading = true;
  errorMessage = '';
  showCreateAccountForm = false;

  isDeleting = false;
  showDeleteConfirm = false;

  /** Nombre visible del usuario (GET /users/me) */
  userName = '';
  showEditProfile = false;
  nameDraft = '';
  savingProfile = false;
  profileError: string | null = null;

  constructor(
    private authService: AuthService,
    private bankAccountService: BankAccountServiceService,
    private router: Router,
    private activeAccountService: ActiveAccountService,
    private http: HttpClient
  ) {}

  ngOnInit(): void {
    this.loadUserProfile();
    this.loadBankAccounts();
    this.loadUserName();
  }

  private loadUserProfile(): void {
    const token = this.authService.getToken();
    if (token) {
      try {
        this.userInfo = jwtDecode<UserInfo>(token);
        if (this.userInfo.iat) {
          this.memberSince = this.formatMemberSince(this.userInfo.iat);
        }
      } catch (error) {
        console.error('Error al decodificar el token:', error);
        this.errorMessage = 'Error al cargar la información del usuario';
      }
    }
  }

  private loadBankAccounts(): void {
    this.bankAccountService.getBankAccounts().subscribe({
      next: (accounts) => {
        this.bankAccounts = accounts;

        // Obtener cuenta activa guardada o establecer la primera como activa
        const savedActiveAccountId = this.activeAccountService.getSavedActiveAccountId();
        let accountToSet: BankAccount | null = null;

        if (savedActiveAccountId) {
          accountToSet = accounts.find(acc => acc.id === savedActiveAccountId) || null;
        }

        if (!accountToSet && accounts.length > 0) {
          accountToSet = accounts[0];
        }

        this.defaultAccount = accountToSet;
        this.activeAccountService.setActiveAccount(accountToSet);

        this.isLoading = false;
      },
      error: (error) => {
        console.error('Error al cargar cuentas bancarias:', error);
        this.errorMessage = 'Error al cargar las cuentas bancarias';
        this.isLoading = false;
      }
    });
  }

  private formatMemberSince(timestamp: number): string {
    const date = new Date(timestamp * 1000);
    return date.toLocaleDateString('es-ES', {
      year: 'numeric',
      month: 'long',
      day: 'numeric'
    });
  }

  getTotalBalance(): number {
    return this.bankAccounts.reduce((total, account) => total + account.currentBalance, 0);
  }

  setAsDefaultAccount(account: BankAccount): void {
    this.defaultAccount = account;
    this.activeAccountService.setActiveAccount(account);
  }

  logout(): void {
    this.authService.logout();
    this.router.navigate(['/login']);
  }

  private loadUserName(): void {
    this.http.get<{ userName: string }>('/api/v1/users/me').subscribe({
      next: (profile) => this.userName = profile.userName,
      error: () => this.userName = ''
    });
  }

  /** Nombre a mostrar: el guardado o, si no hay, la parte del email antes de la @ */
  get displayName(): string {
    return this.userName || (this.userInfo?.sub ?? 'Usuario').split('@')[0];
  }

  editProfile(): void {
    this.nameDraft = this.userName;
    this.profileError = null;
    this.showEditProfile = true;
  }

  closeEditProfile(): void {
    if (this.savingProfile) return;
    this.showEditProfile = false;
  }

  saveProfile(): void {
    const name = this.nameDraft.trim();
    if (!name) {
      this.profileError = 'El nombre no puede estar vacío.';
      return;
    }
    if (name.length > 40) {
      this.profileError = 'El nombre admite como máximo 40 caracteres.';
      return;
    }
    this.savingProfile = true;
    this.profileError = null;
    this.http.patch<{ userName: string }>('/api/v1/users/me', { userName: name }).subscribe({
      next: (profile) => {
        this.userName = profile.userName;
        this.savingProfile = false;
        this.showEditProfile = false;
      },
      error: (err) => {
        this.savingProfile = false;
        this.profileError = err?.error?.message || 'No se pudo guardar el nombre.';
      }
    });
  }

  addBankAccount(): void {
    this.showCreateAccountForm = true;
  }

  onAccountCreated(): void {
    this.loadBankAccounts(); // Recargar las cuentas después de crear una nueva
    this.showCreateAccountForm = false;
  }

  deleteAccount(): void {
    this.isDeleting = true;
    this.http.delete('/api/v1/users/me').subscribe({
      next: () => {
        this.authService.logout();
        this.router.navigate(['/login']);
      },
      error: (err) => {
        this.isDeleting = false;
        this.showDeleteConfirm = false;
        console.error('Error al eliminar la cuenta:', err);
      }
    });
  }

  onModalClosed(): void {
    this.showCreateAccountForm = false;
  }

}
