package com.cineresa.users.dto;

import com.cineresa.users.domain.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserRequest(

        @NotBlank(message = "le nom est obligatoire")
        @Size(max = 100, message = "le nom ne doit pas dépasser 100 caractères")
        String nom,

        @NotBlank(message = "l'email est obligatoire")
        @Email(message = "l'email doit être valide")
        @Size(max = 150, message = "l'email ne doit pas dépasser 150 caractères")
        String email,

        @NotNull(message = "le rôle est obligatoire")
        Role role,

        Boolean actif
) {
}
