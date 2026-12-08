package com.mukunthan.urlshortener.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mukunthan.urlshortener.exception.NotFoundException;
import com.mukunthan.urlshortener.model.UrlMapping;
import com.mukunthan.urlshortener.repository.ClickEventRepository;
import com.mukunthan.urlshortener.repository.UrlMappingRepository;
import com.mukunthan.urlshortener.util.Base62;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
@Service
@Slf4j
@RequiredArgsConstructor
public class UrlService {

    private static final Pattern ALIAS_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{4,30}$");
    private static final Set<String> RESERVED = Set.of("api", "actuator", "error", "favicon.ico");

    private final UrlMappingRepository repo;
    private static final String CACHE_PREFIX = "url:";

    private final ClickEventRepository clickRepo;
    private final StringRedisTemplate redis;

    @Value("${app.cache-ttl-hours}")
    private long cacheTtlHours;
        
    @Transactional(readOnly = true)
    public List<UrlMapping> listForUser(Long userId) {
    return repo.findByUserIdOrderByCreatedAtDesc(userId);
    }

@Transactional
public void delete(String code, Long userId) {
    UrlMapping mapping = repo.findByShortCode(code)
            .filter(m -> userId.equals(m.getUserId()))      // only the owner may delete
            .orElseThrow(() -> new NotFoundException(code)); // same 404 for "not yours" and "doesn't exist"
    clickRepo.deleteByShortCode(code);
    repo.delete(mapping);
    try {
        redis.delete(CACHE_PREFIX + code);                  // cache invalidation
    } catch (Exception e) {
        log.warn("Could not remove '{}' from cache: {}", code, e.getMessage());
    }
}

@Transactional
public UrlMapping create(String url, String alias, Integer expiresInDays, Long userId) {
    validateUrl(url);

    UrlMapping mapping = new UrlMapping();
    mapping.setOriginalUrl(url);
    mapping.setUserId(userId);
        if (expiresInDays != null) {
            mapping.setExpiresAt(Instant.now().plus(expiresInDays, ChronoUnit.DAYS));
        }

        if (alias != null && !alias.isBlank()) {
            validateAlias(alias);
            if (repo.existsByShortCode(alias)) {
                throw new IllegalArgumentException("Alias already taken");
            }
            mapping.setShortCode(alias);
            return repo.save(mapping);
        }

        mapping = repo.save(mapping);                       // 1. database gives us an id
        mapping.setShortCode(Base62.encode(mapping.getId())); // 2. id -> short code
        return mapping;                                     // 3. saved automatically on commit
    }

    public String resolve(String code) {
    String cached = readFromCache(code);
    if (cached != null) {
        return cached;                               // cache hit
    }

    UrlMapping mapping = repo.findByShortCode(code)  // cache miss: ask PostgreSQL
            .orElseThrow(() -> new NotFoundException(code));

    Instant now = Instant.now();
    if (mapping.getExpiresAt() != null && mapping.getExpiresAt().isBefore(now)) {
        throw new NotFoundException(code);
    }

    writeToCache(code, mapping.getOriginalUrl(), ttlFor(mapping, now));
    return mapping.getOriginalUrl();
    }

    private Duration ttlFor(UrlMapping mapping, Instant now) {
        Duration ttl = Duration.ofHours(cacheTtlHours);
        if (mapping.getExpiresAt() != null) {
            Duration untilExpiry = Duration.between(now, mapping.getExpiresAt());
            if (untilExpiry.compareTo(ttl) < 0) {
                ttl = untilExpiry;   // never keep a link in cache past its own expiry
            }
        }
        return ttl;
    }

    private String readFromCache(String code) {
        try {
            return redis.opsForValue().get(CACHE_PREFIX + code);
        } catch (Exception e) {
            log.warn("Redis read failed, falling back to database: {}", e.getMessage());
            return null;
        }
    }

    private void writeToCache(String code, String url, Duration ttl) {
        if (ttl.isZero() || ttl.isNegative()) {
            return;
        }
        try {
            redis.opsForValue().set(CACHE_PREFIX + code, url, ttl);
        } catch (Exception e) {
            log.warn("Redis write failed, continuing without cache: {}", e.getMessage());
        }
    }
    private void validateUrl(String url) {
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            boolean httpOrHttps = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
            if (!httpOrHttps || uri.getHost() == null) {
                throw new IllegalArgumentException("URL must start with http:// or https://");
            }
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid URL");
        }
    }

    private void validateAlias(String alias) {
        if (!ALIAS_PATTERN.matcher(alias).matches()) {
            throw new IllegalArgumentException(
                    "Alias must be 4-30 characters: letters, digits, - or _");
        }
        if (RESERVED.contains(alias.toLowerCase())) {
            throw new IllegalArgumentException("Alias is reserved");
        }
    }
}