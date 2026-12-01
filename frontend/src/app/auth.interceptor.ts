import { Injectable, Injector } from '@angular/core';
import {
  HttpRequest,
  HttpHandler,
  HttpEvent,
  HttpInterceptor,
  HttpErrorResponse
} from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { AuthService } from './services/auth/auth.service';

@Injectable()
export class AuthInterceptor implements HttpInterceptor {

  // Se resuelve de forma diferida para evitar la dependencia circular HttpClient -> interceptor -> AuthService
  constructor(private injector: Injector) {}

  intercept(request: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    const token = localStorage.getItem('authToken');

    if (token) {
      // Clona la petición y añade la cabecera de autorización
      // El formato es "Bearer <tu_token_jwt>"
      request = request.clone({
        setHeaders: {
          Authorization: `Bearer ${token}`
        }
      });

    } else {
      console.warn('No se encontró token de autenticación en el almacenamiento local.');
    }

    return next.handle(request).pipe(
      catchError((error: HttpErrorResponse) => {
        // Interceptar error 401 (Unauthorized)
        // But skip for auth endpoints to avoid circular redirects
        if (error.status === 401 && !this.isAuthEndpoint(request.url)) {
          this.injector.get(AuthService).handleSessionExpired();
        }

        return throwError(() => error);
      })
    );
  }

  private isAuthEndpoint(url: string): boolean {
    return url.includes('/api/v1/auth/');
  }
}
