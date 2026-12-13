package com.cineresa.users.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cineresa.users.domain.Role;
import com.cineresa.users.domain.User;
import com.cineresa.users.dto.UserRequest;
import com.cineresa.users.dto.UserResponse;
import com.cineresa.users.exception.BusinessRuleException;
import com.cineresa.users.exception.ResourceNotFoundException;
import com.cineresa.users.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public List<UserResponse> findAll(Boolean actif, Role role) {
        List<User> users;
        if (actif != null) {
            users = userRepository.findByActif(actif);
        } else if (role != null) {
            users = userRepository.findByRole(role);
        } else {
            users = userRepository.findAll();
        }
        return users.stream().map(UserResponse::from).toList();
    }

    public UserResponse findById(Long id) {
        return UserResponse.from(loadUser(id));
    }

    @Transactional
    public UserResponse create(UserRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BusinessRuleException("EMAIL_ALREADY_USED",
                    "l'email " + email + " est déjà utilisé", 409);
        }
        User user = User.builder()
                .nom(request.nom().trim())
                .email(email)
                .role(request.role())
                .actif(request.actif() == null || request.actif())
                .build();
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserResponse update(Long id, UserRequest request) {
        User user = loadUser(id);
        String email = request.email().trim().toLowerCase();
        userRepository.findByEmailIgnoreCase(email)
                .filter(other -> !other.getId().equals(id))
                .ifPresent(other -> {
                    throw new BusinessRuleException("EMAIL_ALREADY_USED",
                            "l'email " + email + " est déjà utilisé", 409);
                });
        user.setNom(request.nom().trim());
        user.setEmail(email);
        user.setRole(request.role());
        if (request.actif() != null) {
            user.setActif(request.actif());
        }
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserResponse deactivate(Long id) {
        User user = loadUser(id);
        user.setActif(false);
        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public void delete(Long id) {
        userRepository.delete(loadUser(id));
    }

    /**
     * Vérification utilisée par service-reservations en V4 :
     * existence, rôle attendu et état actif.
     */
    public UserResponse validate(Long id) {
        User user = loadUser(id);
        if (!user.isActif()) {
            throw new BusinessRuleException("USER_INACTIVE",
                    "l'utilisateur " + id + " est désactivé", 403);
        }
        return UserResponse.from(user);
    }

    private User loadUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND",
                        "aucun utilisateur avec l'identifiant " + id));
    }
}
