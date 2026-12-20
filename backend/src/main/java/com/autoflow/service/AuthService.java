package com.autoflow.service;

import com.autoflow.dto.AuthDtos.AuthResponse;
import com.autoflow.dto.AuthDtos.LoginRequest;
import com.autoflow.dto.AuthDtos.RegisterRequest;
import com.autoflow.dto.AuthDtos.UserResponse;
import com.autoflow.exception.ApiExceptions.ConflictException;
import com.autoflow.exception.ApiExceptions.InvalidCredentialsException;
import com.autoflow.model.User;
import com.autoflow.repository.UserRepository;
import com.autoflow.security.JwtService;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public AuthResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(request.password()));
        user.setCreatedAt(Instant.now());
        user = users.save(user);
        return toResponse(user);
    }

    public AuthResponse login(LoginRequest request) {
        User user = users.findByEmail(normalize(request.email())).orElseThrow(InvalidCredentialsException::new);
        if (!encoder.matches(request.password(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        return toResponse(user);
    }

    private AuthResponse toResponse(User user) {
        return new AuthResponse(jwt.generateToken(user), new UserResponse(user.getId(), user.getName(), user.getEmail()));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
