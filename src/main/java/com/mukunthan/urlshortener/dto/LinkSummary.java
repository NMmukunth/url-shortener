package com.mukunthan.urlshortener.dto;

import java.time.Instant;

public record LinkSummary(String shortCode, String shortUrl, String originalUrl,
                          Instant createdAt, Instant expiresAt, long totalClicks) {
}