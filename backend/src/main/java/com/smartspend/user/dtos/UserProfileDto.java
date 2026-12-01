package com.smartspend.user.dtos;

/** Datos públicos del perfil del usuario autenticado */
public record UserProfileDto(String userName, String email, Boolean privacyPolicyAccepted) {}
