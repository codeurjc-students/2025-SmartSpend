import { CommonModule } from '@angular/common';
import { Component, Input, OnChanges, OnDestroy } from '@angular/core';
import { Subscription } from 'rxjs';

import { GlobalCategorySummary, GlobalOverview } from '../../../interfaces/chart.interface';
import { ChartsService } from '../../../services/charts.service';

/** Apartado "Visión global" de Gráficos: todas las cuentas del usuario en el período elegido */
@Component({
  selector: 'app-global-overview',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './global-overview.component.html',
  styleUrl: './global-overview.component.css'
})
export class GlobalOverviewComponent implements OnChanges, OnDestroy {
  @Input({ required: true }) year!: number | string;
  /** null = año completo */
  @Input() month: number | string | null = null;

  data: GlobalOverview | null = null;
  loading = true;
  error = false;

  /** Categorías visibles antes de agrupar el resto en "Otras" */
  private readonly maxCategories = 6;
  private sub?: Subscription;

  constructor(private readonly chartsService: ChartsService) {}

  ngOnChanges(): void {
    this.load();
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
  }

  load(): void {
    const year = Number(this.year);
    const month = this.month != null ? Number(this.month) : null;
    if (!year) return;

    this.loading = true;
    this.error = false;
    this.sub?.unsubscribe();
    this.sub = this.chartsService.getGlobalOverview(year, month).subscribe({
      next: (data) => {
        this.data = data;
        this.loading = false;
      },
      error: () => {
        this.error = true;
        this.loading = false;
      }
    });
  }

  get periodLabel(): string {
    if (!this.data) return '';
    if (this.data.month == null) return `Año ${this.data.year}`;
    const label = new Date(this.data.year, this.data.month - 1, 1).toLocaleDateString('es-ES', { month: 'long', year: 'numeric' });
    return label.charAt(0).toUpperCase() + label.slice(1);
  }

  get visibleCategories(): GlobalCategorySummary[] {
    return this.data?.topCategories.slice(0, this.maxCategories) ?? [];
  }

  /** Resto de categorías agrupadas para no alargar la lista */
  get otherCategories(): { count: number; amount: number; percentage: number } | null {
    const rest = this.data?.topCategories.slice(this.maxCategories) ?? [];
    if (rest.length === 0) return null;
    return {
      count: rest.length,
      amount: rest.reduce((sum, c) => sum + Number(c.amount), 0),
      percentage: rest.reduce((sum, c) => sum + c.percentage, 0)
    };
  }

  /** Ancho relativo a la categoría más grande, para que la primera barra ocupe todo */
  categoryBarWidth(c: GlobalCategorySummary): number {
    const max = Number(this.data?.topCategories[0]?.amount ?? 0);
    return max > 0 ? Math.max((Number(c.amount) / max) * 100, 2) : 0;
  }

  accountBalanceShare(balance: number): number {
    const total = this.data?.accounts.reduce((sum, a) => sum + Math.max(Number(a.balance), 0), 0) ?? 0;
    return total > 0 ? Math.round((Math.max(Number(balance), 0) / total) * 100) : 0;
  }
}
