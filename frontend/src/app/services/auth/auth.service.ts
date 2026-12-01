import { Injectable, NgZone, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { Router } from '@angular/router';
import { environment } from '../../environments/environment';
import { HttpClient } from '@angular/common/http';
import { Observable, tap } from 'rxjs';
import { AuthResponse } from './auth-response.model';
import { jwtDecode } from 'jwt-decode';

@Injectable({
  providedIn: 'root'
})
export class AuthService {

  private apiUrl = environment.apiUrl
  private router = inject(Router);
  private zone = inject(NgZone);
  private isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private expiryTimer: ReturnType<typeof setTimeout> | null = null;
  private visibilityListenerAttached = false;

  constructor(private http: HttpClient){}

  /**
   * Programa el cierre automático de la sesión en el instante en que caduca el JWT.
   * Al caducar se limpia la sesión y se redirige al login con un aviso.
   */
  startSessionWatcher(): void {
    if (!this.isBrowser) return;
    this.clearExpiryTimer();

    const token = this.getToken();
    if (!token) return;

    let expMs: number;
    try {
      expMs = (jwtDecode<{ exp: number }>(token).exp ?? 0) * 1000;
    } catch {
      this.handleSessionExpired();
      return;
    }

    const remaining = expMs - Date.now();
    if (remaining <= 0) {
      this.handleSessionExpired();
      return;
    }

    // setTimeout admite como máximo ~24,8 días
    const delay = Math.min(remaining, 2_147_000_000);
    this.zone.runOutsideAngular(() => {
      this.expiryTimer = setTimeout(() => this.zone.run(() => this.handleSessionExpired()), delay);
    });

    // Los navegadores congelan los temporizadores en pestañas en segundo plano:
    // al volver a la pestaña se comprueba de nuevo la caducidad.
    if (!this.visibilityListenerAttached) {
      this.visibilityListenerAttached = true;
      document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'visible' && this.getToken()) {
          this.zone.run(() => this.startSessionWatcher());
        }
      });
    }
  }

  /** Cierra la sesión por caducidad y lleva al login conservando la ruta actual. */
  handleSessionExpired(): void {
    this.clearExpiryTimer();
    const hadSession = !!this.getToken();
    this.logout();

    const currentUrl = this.router.url;
    const onPublicPage = ['/login', '/register', '/politica-privacidad', '/terminos-condiciones']
      .some(r => currentUrl.startsWith(r)) || currentUrl === '/';
    if (onPublicPage) return;

    this.router.navigate(['/login'], {
      queryParams: { returnUrl: currentUrl, ...(hadSession ? { expired: 1 } : {}) }
    });
  }

  private clearExpiryTimer(): void {
    if (this.expiryTimer) {
      clearTimeout(this.expiryTimer);
      this.expiryTimer = null;
    }
  }

  login(email: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`/api/v1/auth/login`, { email, password })
      .pipe(
        tap(response => {
          this.storeToken(response.token);
          this.storePrivacyStatus(response.privacyPolicyAccepted);
          console.log('AuthService: Token almacenado después del login.');
        })
      );
  }

  register(email: string, password: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`/api/v1/auth/register`, {
      email,
      password
    }).pipe(
      tap(response => {
        this.storeToken(response.token);
        this.storePrivacyStatus(response.privacyPolicyAccepted);
        console.log('AuthService: Token almacenado después del registro.');
      })
    );
  }

  private storeToken(token: string): void {
    localStorage.setItem('authToken', token);
    this.startSessionWatcher();
  }

  private storePrivacyStatus(accepted: boolean): void {
    localStorage.setItem('privacyPolicyAccepted', String(accepted));
  }

  getPrivacyStatus(): boolean {
    return localStorage.getItem('privacyPolicyAccepted') === 'true';
  }

  updateLocalPrivacyStatus(accepted: boolean): void {
    this.storePrivacyStatus(accepted);
  }

  isAuthenticated(): boolean {
    const token = localStorage.getItem('authToken');

    if (!token) {
      return false;
    }

    try {
      const decodedToken: any = jwtDecode(token); // Decodifica el token
      const currentTime = Date.now() / 1000; // Tiempo actual en segundos


      if (decodedToken.exp < currentTime) {
        console.log('AuthService: Token expirado. Cerrando sesión.');
        this.logout();
        return false;
      }

      console.log('AuthService: Token válido y no expirado. Usuario autenticado.'); // Mensaje de depuración
      return true; // El token existe y no ha expirado
    } catch (error) {
      console.error('AuthService: Error al decodificar el token JWT o token inválido:', error); // Mensaje de depuración
      this.logout(); // Si hay un error al decodificar, cierra sesión
      return false;
    }
  }

  logout(): void {
    this.clearExpiryTimer();
    localStorage.removeItem('authToken');
    localStorage.removeItem('privacyPolicyAccepted');
    console.log('AuthService: Token eliminado de localStorage. Sesión cerrada.');
  }

  getToken(): string | null {
    return localStorage.getItem('authToken');
  }

  loginWithGoogle(idToken: string): Observable<AuthResponse> {
    return this.http.post<AuthResponse>('/api/v1/auth/google-login', { token: idToken })
      .pipe(
        tap(response => {
          this.storeToken(response.token);
          this.storePrivacyStatus(response.privacyPolicyAccepted);
        })
      );
  }
}
