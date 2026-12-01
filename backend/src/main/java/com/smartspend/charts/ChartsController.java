package com.smartspend.charts;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.smartspend.charts.dtos.BarLineChartDto;
import com.smartspend.charts.dtos.CategoryTrendDto;
import com.smartspend.charts.dtos.FixedExpensesDto;
import com.smartspend.charts.dtos.ForecastBalanceDto;
import com.smartspend.charts.dtos.LineChartDto;
import com.smartspend.charts.dtos.PieChartDto;
import com.smartspend.transaction.TransactionType;

@RestController 
@RequestMapping("/api/v1/charts")
public class ChartsController {
    
    @Autowired
    private ChartsService chartsService;

    @Autowired
    private AnalysisService analysisService;

    @Autowired
    private GlobalOverviewService globalOverviewService;
    
    /**
     * Obtiene estadísticas de categorías por mes para un gráfico de pastel
     * @param accountId ID de la cuenta bancaria
     * @param year Año (ejemplo: 2025)
     * @param month Mes (1-12)
     * @param type Tipo de transacción (INCOME o EXPENSE)
     * @param authentication Usuario autenticado
     * @return Datos para el gráfico de pastel
     */
    /**
     * Visión global de todas las cuentas del usuario en un mes (si se indica month) o en el año completo.
     */
    @GetMapping("/global")
    public ResponseEntity<?> getGlobalOverview(
            @RequestParam int year,
            @RequestParam(required = false) Integer month,
            Authentication authentication) {
        try {
            return ResponseEntity.ok(globalOverviewService.getOverview(authentication.getName(), year, month));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/pie/monthly")
    public ResponseEntity<PieChartDto> getPieChartByMonth(
            @RequestParam Long accountId,
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam TransactionType type,
            Authentication authentication) {
        
        System.out.println("Received request for monthly pie chart with accountId: " + accountId + ", year: " + year + ", month: " + month + ", type: " + type);
        try {
            String userEmail = authentication.getName();
            PieChartDto pieChartData = chartsService.getCategoryStadsByMonth(
                userEmail, 
                accountId, 
                year, 
                month, 
                type
            );
            return ResponseEntity.ok(pieChartData);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * Obtiene estadísticas de categorías por año para un gráfico de pastel
     * @param accountId ID de la cuenta bancaria
     * @param year Año (ejemplo: 2025)
     * @param type Tipo de transacción (INCOME o EXPENSE)
     * @param authentication Usuario autenticado
     * @return Datos para el gráfico de pastel
     */
    @GetMapping("/pie/yearly")
    public ResponseEntity<PieChartDto> getPieChartByYear(
            @RequestParam Long accountId,
            @RequestParam int year,
            @RequestParam TransactionType type,
            Authentication authentication) {
        
        System.out.println("Received request for yearly pie chart with accountId: " + accountId + ", year: " + year + ", type: " + type);
        try {
            String userEmail = authentication.getName();
            PieChartDto pieChartData = chartsService.getCategoryStadsByYear(
                userEmail, 
                accountId, 
                year, 
                type
            );
            return ResponseEntity.ok(pieChartData);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/bar/monthly")
    public ResponseEntity<BarLineChartDto> getBarLineChartMonthly(
        @RequestParam Long accountId,
        @RequestParam int year,
        @RequestParam int month,
        Authentication authentication
    ){
        try {
            String userEmail = authentication.getName();
            BarLineChartDto barLineChartDto = chartsService.getBarLineChartByMonth(
                userEmail, accountId, year, month
            );
            return ResponseEntity.ok(barLineChartDto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/bar/yearly")
    public ResponseEntity<BarLineChartDto> getBarLineChartYearly(
        @RequestParam Long accountId,
        @RequestParam int year,
        Authentication authentication
    ){
        try {
            String userEmail = authentication.getName();
            BarLineChartDto barLineChartDto = chartsService.getBarLineChartByYear(
                userEmail, accountId, year
            );
            return ResponseEntity.ok(barLineChartDto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/timeline/monthly")
    public ResponseEntity<LineChartDto> getTimelineChartMonthly(
        @RequestParam Long accountId,
        @RequestParam int year,
        @RequestParam int month,
        Authentication authentication
    ){
        try {
            String userEmail = authentication.getName();
            LineChartDto lineChartDto = chartsService.getTimeLineChartByMonth(
                userEmail, accountId, year, month
            );
            return ResponseEntity.ok(lineChartDto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/timeline/yearly")
    public ResponseEntity<LineChartDto> getTimelineChartYearly(
        @RequestParam Long accountId,
        @RequestParam int year,
        Authentication authentication
    ){
        try {
            String userEmail = authentication.getName();
            LineChartDto lineChartDto = chartsService.getTimeLineChartByYear(
                userEmail, accountId, year
            );
            return ResponseEntity.ok(lineChartDto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }


    @GetMapping("/category-trend")
    public ResponseEntity<CategoryTrendDto> getCategoryTrends(
        @RequestParam Long accountId,
        Authentication authentication
    ){
        try {
            String userEmail = authentication.getName();
            CategoryTrendDto categoryTrendDto = analysisService.getCategoryTrends(userEmail, accountId, TransactionType.EXPENSE);
            return ResponseEntity.ok(categoryTrendDto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/fixed-expenses")
    public ResponseEntity<FixedExpensesDto> getFixedExpenses(
        @RequestParam Long accountId,
        Authentication authentication
    ){
        try {
            String userEmail = authentication.getName();
            FixedExpensesDto fixedExpensesDto = analysisService.getFixedExpenses(userEmail, accountId);
            return ResponseEntity.ok(fixedExpensesDto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build(); 
       }
    }

    @GetMapping("/forecast-balance")
    public ResponseEntity<ForecastBalanceDto> getForecast(
        @RequestParam Long accountId,
        Authentication authentication
    ){
        try {
            String userEmail = authentication.getName();
            
            BarLineChartDto barLineChartDtoIncome = analysisService.getForecastBalance(userEmail, accountId, TransactionType.INCOME);
            BarLineChartDto barLineChartDtoExpense = analysisService.getForecastBalance(userEmail, accountId, TransactionType.EXPENSE);
            ForecastBalanceDto forecastDto = new ForecastBalanceDto(barLineChartDtoIncome, barLineChartDtoExpense);

            return ResponseEntity.ok(forecastDto);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }

}
