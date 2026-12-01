import { Component, OnInit, PLATFORM_ID, Inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { AuthService } from '../../../services/auth/auth.service';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';

declare const window: any;

@Component({
  selector: 'app-login-register',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './login-register.component.html',
  styleUrls: ['./login-register.component.css']
})
export class LoginRegisterComponent implements OnInit {
  email: string = '';
  password: string = '';
  showPassword = false;
  isSubmitting = false;
  errorMessage: string | null = null;
  sessionExpired = false;
  private returnUrl = '/dashboard';
  private isBrowser: boolean;

  constructor(
    private authService: AuthService,
    private router: Router,
    private route: ActivatedRoute,
    @Inject(PLATFORM_ID) platformId: Object
  ) {
    this.isBrowser = isPlatformBrowser(platformId);
  }

  ngOnInit(): void {
    const params = this.route.snapshot.queryParamMap;
    this.sessionExpired = params.get('expired') === '1';
    const returnUrl = params.get('returnUrl');
    // Solo rutas internas para evitar redirecciones abiertas
    if (returnUrl && returnUrl.startsWith('/') && !returnUrl.startsWith('//') && !returnUrl.startsWith('/login')) {
      this.returnUrl = returnUrl;
    }

    if (!this.isBrowser) return;

    const initGoogle = () => {
      window.google.accounts.id.initialize({
        client_id: environment.googleClientId,
        callback: (response: any) => {
          if (response?.credential && !this.isSubmitting) {
            this.isSubmitting = true;
            this.errorMessage = null;

            this.authService.loginWithGoogle(response.credential).subscribe({
              next: () => this.router.navigateByUrl(this.returnUrl),
              error: (err) => {
                console.error(err);
                this.isSubmitting = false;
                this.errorMessage = 'Error al iniciar sesión con Google';
              }
            });
          }
        }
      });

      const btnContainer = document.getElementById('google-signin-btn');
      if (btnContainer) {
        const wrapper = document.querySelector('.register-card .google-btn-wrapper');
        const wrapperWidth = wrapper ? Math.floor(wrapper.getBoundingClientRect().width) : 280;
        const googleButtonWidth = Math.max(220, Math.min(400, wrapperWidth));

        window.google.accounts.id.renderButton(btnContainer, {
          type: 'standard',
          size: 'large',
          theme: 'filled_blue',
          text: 'signin_with',
          shape: 'rectangular',
          logo_alignment: 'left',
          width: googleButtonWidth
        });
      }
    };

    if (window.google?.accounts?.id) {
      initGoogle();
    } else {
      // El script aún no ha cargado, esperamos el evento de carga
      const script = document.querySelector('script[src*="accounts.google.com/gsi/client"]');
      if (script) {
        script.addEventListener('load', initGoogle);
      }
    }
  }

  onSubmit() {
    if (this.isSubmitting || !this.email.trim() || !this.password.trim()) {
      return;
    }

    this.isSubmitting = true;
    this.errorMessage = null;

    this.authService.login(this.email, this.password).subscribe({
      next: () => {
        this.router.navigateByUrl(this.returnUrl);
      },
      error: (err) => {
        console.error(err);
        this.isSubmitting = false;
        this.errorMessage = 'Email o contraseña incorrectas';
      },
    });
  }

  togglePasswordVisibility(): void {
    this.showPassword = !this.showPassword;
  }
}
