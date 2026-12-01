import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../environments/environment';
import { BudgetOverview, BudgetRequest, BudgetStatus } from '../../interfaces/budget.interface';

@Injectable({ providedIn: 'root' })
export class BudgetService {
  private readonly baseUrl = `${environment.apiUrl}/budgets`;

  constructor(private readonly http: HttpClient) {}

  /** Presupuestos con lo gastado en el mes indicado (por defecto, el actual). month: 1-12 */
  getOverview(year?: number, month?: number): Observable<BudgetOverview> {
    let params = new HttpParams();
    if (year && month) {
      params = params.set('year', year).set('month', month);
    }
    return this.http.get<BudgetOverview>(this.baseUrl, { params });
  }

  create(request: BudgetRequest): Observable<BudgetStatus> {
    return this.http.post<BudgetStatus>(this.baseUrl, request);
  }

  update(id: number, amount: number): Observable<BudgetStatus> {
    return this.http.put<BudgetStatus>(`${this.baseUrl}/${id}`, { amount });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }
}
