package com.smartspend.report;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartspend.report.dtos.ReportResponseDTO;

@RestController
@RequestMapping("/api/v1/report")
public class ReportController {

    private final ReportService reportService;
    private final FinancialReportService financialReportService;

    public ReportController(ReportService reportService, FinancialReportService financialReportService) {
        this.reportService = reportService;
        this.financialReportService = financialReportService;
    }

    /**
     * Datos del informe PDF: mensual (con month) o anual (sin month), de todas las cuentas
     * o de una concreta (accountId, que debe pertenecer al usuario).
     */
    @GetMapping
    public ResponseEntity<?> getFinancialReport(
            @RequestParam int year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) Long accountId,
            Authentication authentication) {
        try {
            return ResponseEntity.ok(financialReportService.build(authentication.getName(), year, month, accountId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
        } catch (jakarta.persistence.EntityNotFoundException e) {
            return ResponseEntity.status(404).body(java.util.Map.of("message", e.getMessage()));
        }
    }
    
    @GetMapping("/report-data")
    public ResponseEntity<ReportResponseDTO> getReportData(
            @RequestParam Long bankAccountId,
            @RequestParam int year,
            @RequestParam int month,
            Authentication authentication) {
        
        try {
            String userEmail = authentication.getName();
            ReportResponseDTO reportData = reportService.getResponseData(bankAccountId, userEmail, year, month);
            return ResponseEntity.ok(reportData);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}
