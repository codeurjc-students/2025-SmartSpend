import { Injectable, signal } from '@angular/core';

export type ConfirmDialogTone = 'success' | 'danger' | 'info';

export interface ConfirmDialogOptions {
  title: string;
  message: string;
  /** Línea destacada opcional (p. ej. importe o fecha) */
  highlight?: string;
  confirmText?: string;
  cancelText?: string;
  tone?: ConfirmDialogTone;
  /** Si es true solo se muestra un botón (aviso informativo) */
  alertOnly?: boolean;
}

interface ActiveDialog extends Required<Omit<ConfirmDialogOptions, 'highlight'>> {
  highlight?: string;
  resolve: (value: boolean) => void;
}

/**
 * Sustituto de window.confirm / window.alert con un modal propio de la app.
 * Uso: `if (!(await this.confirmDialog.confirm({ ... }))) return;`
 */
@Injectable({ providedIn: 'root' })
export class ConfirmDialogService {
  readonly dialog = signal<ActiveDialog | null>(null);

  confirm(options: ConfirmDialogOptions): Promise<boolean> {
    // Si había otro diálogo abierto se resuelve como cancelado
    this.dialog()?.resolve(false);

    return new Promise<boolean>((resolve) => {
      this.dialog.set({
        confirmText: options.alertOnly ? 'Entendido' : 'Confirmar',
        cancelText: 'Cancelar',
        tone: 'info',
        alertOnly: false,
        ...options,
        resolve
      });
    });
  }

  alert(options: Omit<ConfirmDialogOptions, 'alertOnly' | 'cancelText'>): Promise<void> {
    return this.confirm({ tone: 'danger', ...options, alertOnly: true }).then(() => undefined);
  }

  close(result: boolean): void {
    const current = this.dialog();
    if (!current) return;
    this.dialog.set(null);
    current.resolve(result);
  }
}
