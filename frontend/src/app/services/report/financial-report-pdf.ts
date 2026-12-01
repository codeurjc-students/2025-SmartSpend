import jsPDF from 'jspdf';

import { FinancialReport, ReportTransactionLine } from '../../interfaces/report.interface';

/**
 * Dibuja el informe financiero en vectorial con jsPDF (A4 vertical).
 * Módulo puro (sin Angular) para poder generarlo y revisarlo fuera del navegador.
 */

type RGB = [number, number, number];

const C = {
  ink: [15, 23, 42] as RGB,        // slate-900
  text: [30, 41, 59] as RGB,       // slate-800
  muted: [100, 116, 139] as RGB,   // slate-500
  faint: [148, 163, 184] as RGB,   // slate-400
  line: [226, 232, 240] as RGB,    // slate-200
  panel: [241, 245, 249] as RGB,   // slate-100
  zebra: [248, 250, 252] as RGB,   // slate-50
  accent: [8, 145, 178] as RGB,    // cyan-600
  accentSoft: [103, 232, 249] as RGB,
  green: [22, 163, 74] as RGB,
  red: [220, 38, 38] as RGB,
  amber: [217, 119, 6] as RGB,
  white: [255, 255, 255] as RGB
};

const PAGE_W = 210;
const PAGE_H = 297;
const M = 16;                      // margen lateral
const CONTENT_W = PAGE_W - M * 2;
const FOOTER_H = 14;
const MONTHS = ['Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio', 'Julio', 'Agosto',
  'Septiembre', 'Octubre', 'Noviembre', 'Diciembre'];

// ------------------------------------------------------------------ utilidades

// useGrouping 'always': en es-ES Intl no agrupa los miles con 4 cifras (2940 en vez de 2.940)
const grouping = { useGrouping: 'always' } as unknown as Intl.NumberFormatOptions;
const eurFmt = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR', minimumFractionDigits: 2, maximumFractionDigits: 2, ...grouping });
const eurFmt0 = new Intl.NumberFormat('es-ES', { style: 'currency', currency: 'EUR', maximumFractionDigits: 0, ...grouping });

/** jsPDF con fuentes estándar no tiene espacios finos: se normalizan */
function clean(s: string): string {
  return s.replace(/[  ]/g, ' ').replace(/−/g, '-');
}

function eur(n: number | string, decimals = true): string {
  return clean((decimals ? eurFmt : eurFmt0).format(Number(n)));
}

function signedEur(n: number | string): string {
  const v = Number(n);
  return (v > 0 ? '+' : '') + eur(v);
}

function hexToRgb(hex: string | null | undefined, fallback: RGB = C.faint): RGB {
  if (!hex) return fallback;
  const m = /^#?([0-9a-f]{6})$/i.exec(hex.trim());
  if (!m) return fallback;
  const v = parseInt(m[1], 16);
  return [(v >> 16) & 255, (v >> 8) & 255, v & 255];
}

function dateEs(iso: string): string {
  const [y, m, d] = iso.split('-');
  return `${d}/${m}/${y}`;
}

export function reportPeriodLabel(r: FinancialReport): string {
  return r.month ? `${MONTHS[r.month - 1]} ${r.year}` : `Año ${r.year}`;
}

export function reportFileName(r: FinancialReport): string {
  const period = r.month ? `${r.year}-${String(r.month).padStart(2, '0')}` : `${r.year}`;
  const scope = r.accountId ? r.scopeLabel : 'todas-las-cuentas';
  const slug = scope.normalize('NFD').replace(/[̀-ͯ]/g, '').replace(/[^a-zA-Z0-9]+/g, '-').replace(/^-|-$/g, '').toLowerCase();
  return `SmartSpend_informe_${period}_${slug}.pdf`;
}

// ------------------------------------------------------------------ builder

class ReportPdf {
  readonly doc = new jsPDF({ unit: 'mm', format: 'a4', compress: true });
  private y = 0;

  constructor(private readonly r: FinancialReport) {}

  build(): jsPDF {
    this.doc.setProperties({
      title: `Informe SmartSpend · ${reportPeriodLabel(this.r)}`,
      subject: this.r.scopeLabel,
      creator: 'SmartSpend'
    });

    this.header();
    this.kpis();
    this.expenseCategories();
    this.evolution();
    this.budgets();
    this.topExpenses();
    this.transactions();
    this.footers();
    return this.doc;
  }

  // ---------- primitivas

  private fill(c: RGB) { this.doc.setFillColor(c[0], c[1], c[2]); }
  private draw(c: RGB) { this.doc.setDrawColor(c[0], c[1], c[2]); }
  private color(c: RGB) { this.doc.setTextColor(c[0], c[1], c[2]); }

  private font(size: number, style: 'normal' | 'bold' = 'normal', c: RGB = C.text) {
    this.doc.setFont('helvetica', style);
    this.doc.setFontSize(size);
    this.color(c);
  }

  private text(s: string, x: number, y: number, opts?: { align?: 'left' | 'right' | 'center' }) {
    this.doc.text(clean(s), x, y, opts);
  }

  /** Recorta el texto con "…" para que quepa en maxW mm */
  private fit(s: string, maxW: number): string {
    let out = clean(s);
    if (this.doc.getTextWidth(out) <= maxW) return out;
    while (out.length > 1 && this.doc.getTextWidth(out + '...') > maxW) {
      out = out.slice(0, -1);
    }
    return out.trimEnd() + '...';
  }

  private newPage() {
    this.doc.addPage();
    this.y = M + 4;
  }

  /** Salta de página si no caben h mm */
  private ensure(h: number) {
    if (this.y + h > PAGE_H - FOOTER_H - 4) {
      this.newPage();
    }
  }

  private sectionTitle(title: string, subtitle?: string) {
    this.ensure(18);
    this.y += 4;
    this.font(12, 'bold', C.ink);
    this.text(title, M, this.y);
    if (subtitle) {
      this.font(8, 'normal', C.muted);
      this.text(subtitle, PAGE_W - M, this.y, { align: 'right' });
    }
    this.y += 2.5;
    this.draw(C.line);
    this.doc.setLineWidth(0.3);
    this.doc.line(M, this.y, PAGE_W - M, this.y);
    this.y += 6;
  }

  private emptyNote(msg: string) {
    this.font(9, 'normal', C.muted);
    this.text(msg, M, this.y);
    this.y += 8;
  }

  // ---------- secciones

  private header() {
    const r = this.r;
    this.fill(C.ink);
    this.doc.rect(0, 0, PAGE_W, 46, 'F');
    // franja de acento
    this.fill(C.accent);
    this.doc.rect(0, 46, PAGE_W, 1.2, 'F');

    this.font(10, 'bold', C.accentSoft);
    this.text('SMARTSPEND', M, 15);
    this.font(9, 'normal', C.faint);
    this.text(r.month ? 'Informe mensual' : 'Informe anual', PAGE_W - M, 15, { align: 'right' });

    this.font(22, 'bold', C.white);
    this.text(reportPeriodLabel(r), M, 29);

    const generated = new Date(r.generatedAt);
    const gen = isNaN(generated.getTime()) ? '' :
      ` · Generado el ${generated.toLocaleDateString('es-ES')} a las ${generated.toLocaleTimeString('es-ES', { hour: '2-digit', minute: '2-digit' })}`;
    this.font(9, 'normal', C.line);
    this.text(this.fit(`${r.scopeLabel} · ${r.userName}${gen}`, CONTENT_W), M, 38);

    this.y = 58;
  }

  private kpis() {
    const r = this.r;
    const gap = 4;
    const w = (CONTENT_W - gap * 3) / 4;
    const h = 22;
    const netPositive = Number(r.net) >= 0;
    const cards: { label: string; value: string; color: RGB }[] = [
      { label: 'Ingresos', value: eur(r.income), color: C.green },
      { label: 'Gastos', value: eur(r.expenses), color: C.red },
      { label: 'Ahorro (neto)', value: signedEur(r.net), color: netPositive ? C.green : C.red },
      { label: 'Tasa de ahorro', value: r.savingsRate == null ? '-' : `${r.savingsRate} %`, color: C.accent }
    ];

    cards.forEach((c, i) => {
      const x = M + i * (w + gap);
      this.fill(C.panel);
      this.doc.roundedRect(x, this.y, w, h, 2.5, 2.5, 'F');
      this.fill(c.color);
      this.doc.rect(x, this.y + 4, 1.1, h - 8, 'F');
      this.font(8, 'normal', C.muted);
      this.text(c.label, x + 5, this.y + 8);
      this.font(13, 'bold', c.color);
      this.text(this.fit(c.value, w - 8), x + 5, this.y + 16.5);
    });
    this.y += h + 6;

    this.font(8.5, 'normal', C.muted);
    const accounts = r.accountId ? '' : ` (${r.accountNames.join(', ')})`;
    this.text(this.fit(`Saldo en banco${accounts}: ${eur(r.currentBalance)} · Efectivo: ${eur(r.currentCash ?? 0)} · Traspasos y retiradas de cajero no cuentan como ingreso ni gasto.`, CONTENT_W), M, this.y);
    this.y += 6;
  }

  private expenseCategories() {
    const cats = this.r.expenseCategories;
    this.sectionTitle('Gastos por categoría', cats.length ? `${cats.length} ${cats.length === 1 ? 'categoría' : 'categorías'}` : undefined);
    if (cats.length === 0) {
      this.emptyNote('No hay gastos en este período.');
      return;
    }

    const shown = cats.slice(0, 10);
    const rest = cats.slice(10);
    const max = Math.max(...shown.map(c => Number(c.amount)), 1);
    const labelW = 44;
    const valueW = 40;
    const barX = M + labelW;
    const barMaxW = CONTENT_W - labelW - valueW - 4;
    const rowH = 7;

    for (const c of shown) {
      this.ensure(rowH);
      const cy = this.y;
      this.fill(hexToRgb(c.color));
      this.doc.circle(M + 1.6, cy - 1.2, 1.4, 'F');
      this.font(9, 'normal', C.text);
      this.text(this.fit(c.name, labelW - 6), M + 5, cy);

      this.fill(C.panel);
      this.doc.roundedRect(barX, cy - 3.4, barMaxW, 3.6, 1.2, 1.2, 'F');
      this.fill(hexToRgb(c.color));
      const w = Math.max((Number(c.amount) / max) * barMaxW, 1.5);
      this.doc.roundedRect(barX, cy - 3.4, w, 3.6, 1.2, 1.2, 'F');

      this.font(9, 'bold', C.text);
      this.text(eur(c.amount), PAGE_W - M - 11, cy, { align: 'right' });
      this.font(8, 'normal', C.muted);
      this.text(`${c.percentage} %`, PAGE_W - M, cy, { align: 'right' });
      this.y += rowH;
    }

    if (rest.length) {
      const amount = rest.reduce((s, c) => s + Number(c.amount), 0);
      this.font(8, 'normal', C.muted);
      this.text(`+ ${rest.length} categorías más: ${eur(amount)}`, M + 5, this.y);
      this.y += 6;
    }
    this.y += 2;
  }

  private evolution() {
    const rows = this.r.breakdown;
    const isMonthly = !!this.r.month;
    this.sectionTitle(isMonthly ? 'Evolución por semanas' : 'Evolución mensual');

    const hasData = rows.some(p => Number(p.income) > 0 || Number(p.expenses) > 0);
    if (!hasData) {
      this.emptyNote('No hay movimientos en este período.');
      return;
    }

    const chartH = 42;
    const labelH = 10;
    this.ensure(chartH + labelH + 8);

    // leyenda, alineada con el título de la sección (por encima de la línea)
    const ly = this.y - 8.5;
    this.fill(C.green);
    this.doc.rect(PAGE_W - M - 44, ly - 2.6, 2.8, 2.8, 'F');
    this.font(8, 'normal', C.muted);
    this.text('Ingresos', PAGE_W - M - 40, ly);
    this.fill(C.red);
    this.doc.rect(PAGE_W - M - 21, ly - 2.6, 2.8, 2.8, 'F');
    this.text('Gastos', PAGE_W - M - 17, ly);

    const top = this.y;
    const base = top + chartH;
    const max = Math.max(...rows.map(p => Math.max(Number(p.income), Number(p.expenses))), 1);

    // líneas guía
    this.draw(C.line);
    this.doc.setLineWidth(0.2);
    for (let i = 0; i <= 4; i++) {
      const gy = base - (chartH * i) / 4;
      this.doc.line(M + 16, gy, PAGE_W - M, gy);
      this.font(7, 'normal', C.faint);
      this.text(eur((max * i) / 4, false), M + 14, gy + 1, { align: 'right' });
    }

    const plotX = M + 18;
    const plotW = CONTENT_W - 18;
    const slot = plotW / rows.length;
    const barW = Math.min(slot * 0.32, 9);

    rows.forEach((p, i) => {
      const cx = plotX + slot * i + slot / 2;
      const hi = (Number(p.income) / max) * chartH;
      const he = (Number(p.expenses) / max) * chartH;
      if (hi > 0) {
        this.fill(C.green);
        this.doc.rect(cx - barW - 0.4, base - hi, barW, hi, 'F');
      }
      if (he > 0) {
        this.fill(C.red);
        this.doc.rect(cx + 0.4, base - he, barW, he, 'F');
      }
      this.font(7.5, 'normal', C.muted);
      this.text(p.label, cx, base + 4.5, { align: 'center' });
      const net = Number(p.net);
      if (Number(p.income) > 0 || Number(p.expenses) > 0) {
        this.font(7, 'bold', net >= 0 ? C.green : C.red);
        this.text(signedEur(Math.round(net)).replace(',00', ''), cx, base + 8.5, { align: 'center' });
      }
    });

    this.y = base + labelH + 4;
  }

  private budgets() {
    const list = this.r.budgets;
    if (!this.r.month || this.r.accountId || list.length === 0) return;

    this.sectionTitle('Presupuestos del mes');
    const cols = { name: M, limit: M + 78, spent: M + 108, pct: M + 132, status: PAGE_W - M };
    this.font(7.5, 'bold', C.muted);
    this.text('PRESUPUESTO', cols.name, this.y);
    this.text('LÍMITE', cols.limit, this.y, { align: 'right' });
    this.text('GASTADO', cols.spent, this.y, { align: 'right' });
    this.text('USO', cols.pct, this.y, { align: 'right' });
    this.text('ESTADO', cols.status, this.y, { align: 'right' });
    this.y += 5;

    for (const b of list) {
      this.ensure(7);
      const statusColor = b.status === 'EXCEEDED' ? C.red : b.status === 'WARNING' ? C.amber : C.green;
      const statusLabel = b.status === 'EXCEEDED' ? 'Superado' : b.status === 'WARNING' ? 'Cerca del límite' : 'En orden';
      this.font(9, b.name === 'Total del mes' ? 'bold' : 'normal', C.text);
      this.text(this.fit(b.name, 60), cols.name, this.y);
      this.font(9, 'normal', C.text);
      this.text(eur(b.amount), cols.limit, this.y, { align: 'right' });
      this.text(eur(b.spent), cols.spent, this.y, { align: 'right' });
      this.font(9, 'bold', statusColor);
      this.text(`${b.percentage} %`, cols.pct, this.y, { align: 'right' });
      this.text(statusLabel, cols.status, this.y, { align: 'right' });
      this.draw(C.line);
      this.doc.setLineWidth(0.2);
      this.doc.line(M, this.y + 2.2, PAGE_W - M, this.y + 2.2);
      this.y += 6.5;
    }
    this.y += 2;
  }

  private topExpenses() {
    const list = this.r.topExpenses;
    if (list.length === 0) return;
    // Mantener la lista entera en la misma página
    this.ensure(18 + list.length * 6.5);
    this.sectionTitle('Mayores gastos');
    for (const t of list) {
      this.ensure(7);
      this.font(8.5, 'normal', C.muted);
      this.text(dateEs(t.date), M, this.y);
      this.font(9, 'bold', C.text);
      this.text(this.fit(t.cash ? `${t.title} (efectivo)` : t.title, 70), M + 22, this.y);
      this.font(8.5, 'normal', C.muted);
      this.text(this.fit(`${t.category}${this.r.accountId ? '' : ' · ' + t.account}`, 52), M + 96, this.y);
      this.font(9, 'bold', C.red);
      this.text(eur(t.amount), PAGE_W - M, this.y, { align: 'right' });
      this.y += 6.5;
    }
    this.y += 2;
  }

  private transactions() {
    const list = this.r.transactions;
    // Empieza en la misma página si cabe el título, la cabecera y unas filas
    this.ensure(40);
    this.sectionTitle('Detalle de movimientos', `${list.length} ${list.length === 1 ? 'movimiento' : 'movimientos'}`);
    if (list.length === 0) {
      this.emptyNote('No hay movimientos en este período.');
      return;
    }

    const showAccount = !this.r.accountId;
    const cols = showAccount
      ? { date: M + 2, title: M + 22, cat: M + 86, acc: M + 122, amount: PAGE_W - M - 2, titleW: 60, catW: 33, accW: 28 }
      : { date: M + 2, title: M + 22, cat: M + 104, acc: 0, amount: PAGE_W - M - 2, titleW: 78, catW: 40, accW: 0 };

    const header = () => {
      this.fill(C.ink);
      this.doc.rect(M, this.y - 4.6, CONTENT_W, 7, 'F');
      this.font(7.5, 'bold', C.white);
      this.text('FECHA', cols.date, this.y);
      this.text('CONCEPTO', cols.title, this.y);
      this.text('CATEGORÍA', cols.cat, this.y);
      if (showAccount) this.text('CUENTA', cols.acc, this.y);
      this.text('IMPORTE', cols.amount, this.y, { align: 'right' });
      this.y += 6.5;
    };

    header();
    list.forEach((t: ReportTransactionLine, i: number) => {
      if (this.y + 6 > PAGE_H - FOOTER_H - 4) {
        this.newPage();
        header();
      }
      if (i % 2 === 1) {
        this.fill(C.zebra);
        this.doc.rect(M, this.y - 4.3, CONTENT_W, 6.2, 'F');
      }
      const income = t.type === 'INCOME';
      this.font(8.5, 'normal', C.muted);
      this.text(dateEs(t.date), cols.date, this.y);
      this.font(8.5, 'normal', C.text);
      if (t.cash) {
        // Etiqueta "EFECTIVO" antes del concepto
        const tagW = 15;
        this.fill(C.panel);
        this.doc.roundedRect(cols.title, this.y - 3.3, tagW - 1.5, 4.3, 1.2, 1.2, 'F');
        this.font(6.3, 'bold', C.green);
        this.text('EFECTIVO', cols.title + 1.1, this.y - 0.2);
        this.font(8.5, 'normal', C.text);
        this.text(this.fit(t.title, cols.titleW - tagW), cols.title + tagW, this.y);
      } else {
        this.text(this.fit(t.title, cols.titleW), cols.title, this.y);
      }
      this.fill(hexToRgb(t.categoryColor));
      this.doc.circle(cols.cat + 1, this.y - 1.1, 1, 'F');
      this.font(8, 'normal', C.muted);
      this.text(this.fit(t.category, cols.catW - 3), cols.cat + 3, this.y);
      if (showAccount) this.text(this.fit(t.account, cols.accW), cols.acc, this.y);
      this.font(8.5, 'bold', income ? C.green : C.red);
      this.text(`${income ? '+' : '-'}${eur(t.amount)}`, cols.amount, this.y, { align: 'right' });
      this.y += 6.2;
    });
  }

  private footers() {
    const total = this.doc.getNumberOfPages();
    for (let i = 1; i <= total; i++) {
      this.doc.setPage(i);
      const fy = PAGE_H - 9;
      this.draw(C.line);
      this.doc.setLineWidth(0.3);
      this.doc.line(M, fy - 4, PAGE_W - M, fy - 4);
      this.font(7.5, 'normal', C.faint);
      this.text(`SmartSpend · ${reportPeriodLabel(this.r)} · ${this.r.scopeLabel}`, M, fy);
      this.text(`Página ${i} de ${total}`, PAGE_W - M, fy, { align: 'right' });
    }
  }
}

export function buildFinancialReportPdf(report: FinancialReport): jsPDF {
  return new ReportPdf(report).build();
}
