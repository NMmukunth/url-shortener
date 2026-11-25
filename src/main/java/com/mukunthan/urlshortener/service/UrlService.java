package com.mukunthan.urlshortener.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mukunthan.urlshortener.exception.NotFoundException;
import com.mukunthan.urlshortener.model.UrlMapping;
import com.mukunthan.urlshortener.repository.UrlMappingRepository;
import com.mukunthan.urlshortener.util.Base62;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UrlService {

    private static final Pattern ALIAS_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{4,30}$");
    private static final Set<String> RESERVED = Set.of("api", "actuator", "error", "favicon.ico");

    private final UrlMappingRepository repo;

    @Transactional
    public UrlMapping create(String url, String alias, Integer expiresInDays) {
        validateUrl(url);

        UrlMapping mapping = new UrlMapping();
        mapping.setOriginalUrl(url);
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

    @Transactional(readOnly = true)
    public String resolve(String code) {
        UrlMapping mapping = repo.findByShortCode(code)
                .orElseThrow(() -> new NotFoundException(code));
        if (mapping.getExpiresAt() != null && mapping.getExpiresAt().isBefore(Instant.now())) {
            throw new NotFoundException(code);
        }
        return mapping.getOriginalUrl();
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