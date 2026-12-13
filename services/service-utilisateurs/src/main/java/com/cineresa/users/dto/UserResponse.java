package com.cineresa.users.dto;

import com.cineresa.users.domain.Role;
import com.cineresa.users.domain.User;

public record UserResponse(
        Long id,
        String nom,
        String email,
        Role role,
        boolean actif
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getNom(), user.getEmail(), user.getRole(), user.isActif());
    }
}
