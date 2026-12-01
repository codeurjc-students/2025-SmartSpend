import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { environment } from '../environments/environment';
import { FinancialReport } from '../interfaces/report.interface';

export interface ReportRequest {
  year: number;
  /** 1-12; null o undefined = informe anual */
  month?: number | null;
  /** null o undefined = todas las cuentas */
  accountId?: number | null;
}

@Injectable({
  providedIn: 'root'
})
export class ReportService {

  private readonly apiUrl = `${environment.apiUrl}/report`;

  constructor(private readonly http: HttpClient) {}

  /** Datos del informe (mensual o anual, todas las cuentas o una) */
  getReport(request: ReportRequest): Observable<FinancialReport> {
    let params = new HttpParams().set('year', request.year);
    if (request.month) params = params.set('month', request.month);
    if (request.accountId) params = params.set('accountId', request.accountId);
    return this.http.get<FinancialReport>(this.apiUrl, { params });
  }

  /**
   * Genera el PDF en el navegador y lo descarga.
   * El generador (jsPDF) se carga bajo demanda para no engordar la carga inicial de la app.
   */
  async downloadPdf(report: FinancialReport): Promise<string> {
    const { buildFinancialReportPdf, reportFileName } = await import('./report/financial-report-pdf');
    const fileName = reportFileName(report);
    buildFinancialReportPdf(report).save(fileName);
    return fileName;
  }
}
