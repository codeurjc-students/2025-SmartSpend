import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../../environments/environment';
import { SavingsOverview } from '../../interfaces/savings.interface';

@Injectable({ providedIn: 'root' })
export class SavingsService {
  private readonly baseUrl = `${environment.apiUrl}/savings`;

  constructor(private readonly http: HttpClient) {}

  /** Ahorro del mes (month 1-12) con 6 meses de histórico */
  getOverview(year?: number, month?: number): Observable<SavingsOverview> {
    let params = new HttpParams();
    if (year && month) {
      params = params.set('year', year).set('month', month);
    }
    return this.http.get<SavingsOverview>(this.baseUrl, { params });
  }

  setGoal(amount: number): Observable<{ goal: number }> {
    return this.http.put<{ goal: number }>(`${this.baseUrl}/goal`, { amount });
  }

  removeGoal(): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/goal`);
  }
}
