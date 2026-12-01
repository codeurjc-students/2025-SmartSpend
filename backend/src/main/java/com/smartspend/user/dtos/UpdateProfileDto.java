package com.smartspend.user.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileDto(
    @NotBlank(message = "El nombre no puede estar vacío")
    @Size(max = 40, message = "El nombre admite como máximo 40 caracteres")
    String userName
) {}
