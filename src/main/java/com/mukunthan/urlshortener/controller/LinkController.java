package com.mukunthan.urlshortener.controller;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mukunthan.urlshortener.dto.LinkSummary;
import com.mukunthan.urlshortener.model.UrlMapping;
import com.mukunthan.urlshortener.security.AuthUser;
import com.mukunthan.urlshortener.service.AnalyticsService;
import com.mukunthan.urlshortener.service.UrlService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/links")
@RequiredArgsConstructor
public class LinkController {

    private final UrlService service;
    private final AnalyticsService analytics;

    @Value("${app.base-url}")
    private String baseUrl;

    @GetMapping
    public List<LinkSummary> myLinks(@AuthenticationPrincipal AuthUser user) {
        List<UrlMapping> links = service.listForUser(user.id());
        Map<String, Long> totals = analytics.totalsFor(
                links.stream().map(UrlMapping::getShortCode).toList());
        return links.stream()
                .map(l -> new LinkSummary(
                        l.getShortCode(),
                        baseUrl + "/" + l.getShortCode(),
                        l.getOriginalUrl(),
                        l.getCreatedAt(),
                        l.getExpiresAt(),
                        totals.getOrDefault(l.getShortCode(), 0L)))
                .toList();
    }

    @DeleteMapping("/{code}")
    public ResponseEntity<Void> delete(@PathVariable String code, @AuthenticationPrincipal AuthUser user) {
        service.delete(code, user.id());
        return ResponseEntity.noContent().build();
    }
}