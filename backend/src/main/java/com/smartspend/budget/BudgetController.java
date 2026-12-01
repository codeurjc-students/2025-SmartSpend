package com.smartspend.budget;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartspend.budget.dtos.BudgetOverviewDto;
import com.smartspend.budget.dtos.BudgetRequestDto;
import com.smartspend.budget.dtos.BudgetStatusDto;

import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/budgets")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    /** Presupuestos del usuario con lo gastado en el mes indicado (por defecto, el actual) */
    @GetMapping
    public ResponseEntity<BudgetOverviewDto> getOverview(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            Authentication authentication) {
        return ResponseEntity.ok(budgetService.getOverview(authentication.getName(), year, month));
    }

    @PostMapping
    public ResponseEntity<BudgetStatusDto> create(@Valid @RequestBody BudgetRequestDto request, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(budgetService.create(authentication.getName(), request));
    }

    @PutMapping("/{budgetId}")
    public ResponseEntity<BudgetStatusDto> update(@PathVariable Long budgetId,
                                                  @Valid @RequestBody BudgetRequestDto request,
                                                  Authentication authentication) {
        return ResponseEntity.ok(budgetService.update(authentication.getName(), budgetId, request));
    }

    @DeleteMapping("/{budgetId}")
    public ResponseEntity<Void> delete(@PathVariable Long budgetId, Authentication authentication) {
        budgetService.delete(authentication.getName(), budgetId);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
            .findFirst()
            .map(error -> error.getDefaultMessage())
            .orElse("Datos no válidos");
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(EntityNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
    }
}
