package com.mukunthan.urlshortener.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import com.mukunthan.urlshortener.exception.NotFoundException;
import com.mukunthan.urlshortener.model.UrlMapping;
import com.mukunthan.urlshortener.repository.ClickEventRepository;
import com.mukunthan.urlshortener.repository.UrlMappingRepository;
import com.mukunthan.urlshortener.service.UrlService;

@ExtendWith(MockitoExtension.class)
class UrlServiceTest {

    @Mock UrlMappingRepository repo;
    @Mock ClickEventRepository clickRepo;
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> valueOps;

    @InjectMocks UrlService service;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "cacheTtlHours", 24L);
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
    }

    private UrlMapping mapping(String code, String url, Instant expiresAt, Long userId) {
        UrlMapping m = new UrlMapping();
        m.setId(1L);
        m.setShortCode(code);
        m.setOriginalUrl(url);
        m.setExpiresAt(expiresAt);
        m.setUserId(userId);
        return m;
    }

    // ---------- create ----------

    @Test
    void create_generatesBase62CodeFromDatabaseId() {
        when(repo.save(any(UrlMapping.class))).thenAnswer(inv -> {
            UrlMapping m = inv.getArgument(0);
            m.setId(125L);               // pretend the database assigned id 125
            return m;
        });

        UrlMapping result = service.create("https://example.com", null, null, null);

        assertEquals("21", result.getShortCode());   // 125 in Base62
        assertNull(result.getExpiresAt());
        assertNull(result.getUserId());
    }

    @Test
    void create_storesOwnerAndExpiry() {
        when(repo.save(any(UrlMapping.class))).thenAnswer(inv -> {
            UrlMapping m = inv.getArgument(0);
            m.setId(1L);
            return m;
        });

        UrlMapping result = service.create("https://example.com", null, 7, 42L);

        assertEquals(42L, result.getUserId());
        assertNotNull(result.getExpiresAt());
        assertTrue(result.getExpiresAt().isAfter(Instant.now().plus(6, ChronoUnit.DAYS)));
    }

    @Test
    void create_usesCustomAlias() {
        when(repo.existsByShortCode("my-site")).thenReturn(false);
        when(repo.save(any(UrlMapping.class))).thenAnswer(inv -> inv.getArgument(0));

        UrlMapping result = service.create("https://example.com", "my-site", null, null);

        assertEquals("my-site", result.getShortCode());
    }

    @Test
    void create_rejectsTakenAlias() {
        when(repo.existsByShortCode("my-site")).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> service.create("https://example.com", "my-site", null, null));
        verify(repo, never()).save(any(UrlMapping.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "has space", "bad/slash", "error", "ACTUATOR"})
    void create_rejectsInvalidOrReservedAliases(String alias) {
        assertThrows(IllegalArgumentException.class,
                () -> service.create("https://example.com", alias, null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"hello", "ftp://example.com", "javascript:alert(1)", "https://", "//example.com"})
    void create_rejectsInvalidUrls(String url) {
        assertThrows(IllegalArgumentException.class, () -> service.create(url, null, null, null));
        verify(repo, never()).save(any(UrlMapping.class));
    }

    // ---------- resolve ----------

    @Test
    void resolve_cacheHit_neverTouchesDatabase() {
        when(valueOps.get("url:abc123")).thenReturn("https://cached.example");

        assertEquals("https://cached.example", service.resolve("abc123"));
        verifyNoInteractions(repo);
    }

    @Test
    void resolve_cacheMiss_readsDatabaseAndFillsCache() {
        when(valueOps.get("url:abc123")).thenReturn(null);
        when(repo.findByShortCode("abc123"))
                .thenReturn(Optional.of(mapping("abc123", "https://db.example", null, null)));

        assertEquals("https://db.example", service.resolve("abc123"));
        verify(valueOps).set(eq("url:abc123"), eq("https://db.example"), eq(Duration.ofHours(24)));
    }

    @Test
    void resolve_cacheTtlNeverExceedsLinkExpiry() {
        Instant expiry = Instant.now().plus(2, ChronoUnit.HOURS);
        when(valueOps.get("url:abc123")).thenReturn(null);
        when(repo.findByShortCode("abc123"))
                .thenReturn(Optional.of(mapping("abc123", "https://db.example", expiry, null)));

        service.resolve("abc123");

        ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
        verify(valueOps).set(eq("url:abc123"), eq("https://db.example"), ttl.capture());
        assertTrue(ttl.getValue().compareTo(Duration.ofHours(2)) <= 0);
    }

    @Test
    void resolve_unknownCode_throwsNotFound() {
        when(valueOps.get("url:nope")).thenReturn(null);
        when(repo.findByShortCode("nope")).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> service.resolve("nope"));
    }

    @Test
    void resolve_expiredLink_throwsNotFoundAndIsNotCached() {
        when(valueOps.get("url:old")).thenReturn(null);
        when(repo.findByShortCode("old")).thenReturn(Optional.of(
                mapping("old", "https://x.example", Instant.now().minusSeconds(60), null)));

        assertThrows(NotFoundException.class, () -> service.resolve("old"));
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void resolve_whenRedisIsDown_fallsBackToDatabase() {
        when(valueOps.get(anyString())).thenThrow(new RuntimeException("Redis is down"));
        doThrow(new RuntimeException("Redis is down"))
                .when(valueOps).set(anyString(), anyString(), any(Duration.class));
        when(repo.findByShortCode("abc123"))
                .thenReturn(Optional.of(mapping("abc123", "https://db.example", null, null)));

        assertEquals("https://db.example", service.resolve("abc123"));
    }

    // ---------- delete ----------

    @Test
    void delete_byOwner_removesLinkClicksAndCacheEntry() {
        UrlMapping m = mapping("my-site", "https://x.example", null, 7L);
        when(repo.findByShortCode("my-site")).thenReturn(Optional.of(m));

        service.delete("my-site", 7L);

        verify(clickRepo).deleteByShortCode("my-site");
        verify(repo).delete(m);
        verify(redis).delete("url:my-site");
    }

    @Test
    void delete_byAnotherUser_isTreatedAsNotFound() {
        when(repo.findByShortCode("my-site"))
                .thenReturn(Optional.of(mapping("my-site", "https://x.example", null, 7L)));

        assertThrows(NotFoundException.class, () -> service.delete("my-site", 99L));
        verify(repo, never()).delete(any(UrlMapping.class));
        verify(redis, never()).delete(anyString());
    }
}