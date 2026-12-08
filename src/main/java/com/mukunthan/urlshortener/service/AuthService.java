package com.mukunthan.urlshortener.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mukunthan.urlshortener.dto.AuthResponse;
import com.mukunthan.urlshortener.dto.LoginRequest;
import com.mukunthan.urlshortener.dto.RegisterRequest;
import com.mukunthan.urlshortener.exception.UnauthorizedException;
import com.mukunthan.urlshortener.model.User;
import com.mukunthan.urlshortener.repository.UserRepository;
import com.mukunthan.urlshortener.security.JwtService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmail(email)) {
            throw new IllegalArgumentException("Email already registered");
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(request.password()));
        user = users.save(user);
        return new AuthResponse(jwt.generateToken(user.getId(), user.getEmail()), user.getEmail());
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        User user = users.findByEmail(email)
                .filter(u -> encoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        return new AuthResponse(jwt.generateToken(user.getId(), user.getEmail()), user.getEmail());
    }
}