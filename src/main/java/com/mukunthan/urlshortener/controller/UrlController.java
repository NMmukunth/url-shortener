package com.mukunthan.urlshortener.controller;

import java.net.URI;
import java.time.Instant;
import com.mukunthan.urlshortener.security.AuthUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.mukunthan.urlshortener.dto.ShortenRequest;
import com.mukunthan.urlshortener.dto.ShortenResponse;
import com.mukunthan.urlshortener.dto.StatsResponse;
import com.mukunthan.urlshortener.model.UrlMapping;
import com.mukunthan.urlshortener.service.AnalyticsService;
import com.mukunthan.urlshortener.service.UrlService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class UrlController {

    private final UrlService service;
    private final AnalyticsService analytics;

    @Value("${app.base-url}")
    private String baseUrl;

    

    @GetMapping("/{code}")
    public ResponseEntity<Void> redirect(
            @PathVariable String code,
            @RequestHeader(value = "Referer", required = false) String referrer,
            @RequestHeader(value = "User-Agent", required = false) String userAgent) {

        String target = service.resolve(code);                    // 1. find the URL (fast)
        analytics.record(code, referrer, userAgent, Instant.now()); // 2. hand off, returns instantly
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(target))
                .build();                                         // 3. redirect right away
    }
    @PostMapping("/api/shorten")
public ResponseEntity<ShortenResponse> shorten(@Valid @RequestBody ShortenRequest request,
                                               @AuthenticationPrincipal AuthUser user) {
    Long userId = (user == null) ? null : user.id();
    UrlMapping mapping = service.create(request.url(), request.alias(), request.expiresInDays(), userId);
    String shortUrl = baseUrl + "/" + mapping.getShortCode();
    return ResponseEntity.status(HttpStatus.CREATED).body(new ShortenResponse(shortUrl));
}

@GetMapping("/api/stats/{code}")
public StatsResponse stats(@PathVariable String code, @AuthenticationPrincipal AuthUser user) {
    return analytics.stats(code, user);
}

   
}