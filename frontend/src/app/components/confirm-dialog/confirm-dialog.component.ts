import { Component, ElementRef, HostListener, ViewChild, effect } from '@angular/core';
import { ConfirmDialogService } from '../../services/confirm-dialog/confirm-dialog.service';

@Component({
  selector: 'app-confirm-dialog',
  standalone: true,
  templateUrl: './confirm-dialog.component.html',
  styleUrl: './confirm-dialog.component.css'
})
export class ConfirmDialogComponent {
  @ViewChild('confirmButton') confirmButton?: ElementRef<HTMLButtonElement>;

  private previouslyFocused: HTMLElement | null = null;

  constructor(readonly confirmDialog: ConfirmDialogService) {
    effect(() => {
      if (this.confirmDialog.dialog()) {
        this.previouslyFocused = document.activeElement as HTMLElement | null;
        // Esperar a que se pinte el modal para mover el foco al botón principal
        setTimeout(() => this.confirmButton?.nativeElement.focus());
      } else if (this.previouslyFocused) {
        this.previouslyFocused.focus?.();
        this.previouslyFocused = null;
      }
    });
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    if (this.confirmDialog.dialog()) this.confirmDialog.close(false);
  }
}
