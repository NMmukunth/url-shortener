package com.mukunthan.urlshortener.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.mukunthan.urlshortener.security.AuthUser;
import com.mukunthan.urlshortener.security.JwtService;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234";
    private final JwtService jwt = new JwtService(SECRET, 60);

    @Test
    void tokenRoundTrip() {
        String token = jwt.generateToken(42L, "a@b.com");

        AuthUser user = jwt.parse(token).orElseThrow();

        assertEquals(42L, user.id());
        assertEquals("a@b.com", user.email());
    }

    @Test
    void rejectsGarbage() {
        assertTrue(jwt.parse("not-a-token").isEmpty());
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        JwtService other = new JwtService("another-secret-another-secret-another-1", 60);

        assertTrue(jwt.parse(other.generateToken(1L, "x@y.com")).isEmpty());
    }

    @Test
    void rejectsExpiredToken() {
        JwtService alreadyExpired = new JwtService(SECRET, -1);   // expires 1 minute in the past

        assertTrue(jwt.parse(alreadyExpired.generateToken(1L, "x@y.com")).isEmpty());
    }
}