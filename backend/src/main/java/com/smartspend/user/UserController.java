package com.smartspend.user;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    @Autowired
    private UserService userService;

    @org.springframework.web.bind.annotation.GetMapping("/me")
    public ResponseEntity<com.smartspend.user.dtos.UserProfileDto> getProfile(@AuthenticationPrincipal String userEmail) {
        return ResponseEntity.ok(userService.getProfile(userEmail));
    }

    @PatchMapping("/me")
    public ResponseEntity<com.smartspend.user.dtos.UserProfileDto> updateProfile(
            @AuthenticationPrincipal String userEmail,
            @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody com.smartspend.user.dtos.UpdateProfileDto request) {
        return ResponseEntity.ok(userService.updateUserName(userEmail, request.userName()));
    }

    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ResponseEntity<java.util.Map<String, String>> handleValidation(org.springframework.web.bind.MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
            .findFirst().map(e -> e.getDefaultMessage()).orElse("Datos no válidos");
        return ResponseEntity.badRequest().body(java.util.Map.of("message", message));
    }

    @PatchMapping("/me/accept-privacy")
    public ResponseEntity<Void> acceptPrivacyPolicy(@AuthenticationPrincipal String userEmail) {
        userService.acceptPrivacyPolicy(userEmail);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal String userEmail) {
        userService.deleteAccount(userEmail);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<Void> handleNotFound() {
        return ResponseEntity.notFound().build();
    }
}
