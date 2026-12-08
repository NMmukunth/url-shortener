package com.mukunthan.urlshortener.service;
import com.mukunthan.urlshortener.model.UrlMapping;
import com.mukunthan.urlshortener.security.AuthUser;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mukunthan.urlshortener.dto.DailyClicks;
import com.mukunthan.urlshortener.dto.StatsResponse;
import com.mukunthan.urlshortener.exception.NotFoundException;
import com.mukunthan.urlshortener.model.ClickEvent;
import com.mukunthan.urlshortener.model.UrlMapping;
import com.mukunthan.urlshortener.repository.ClickEventRepository;
import com.mukunthan.urlshortener.repository.UrlMappingRepository;
import com.mukunthan.urlshortener.security.AuthUser;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@RequiredArgsConstructor
public class AnalyticsService {

    private final ClickEventRepository clickRepo;
    private final UrlMappingRepository urlRepo;

    @Async("analyticsExecutor")
    public void record(String code, String referrer, String userAgent, Instant clickedAt) {
        try {
            log.debug("Recording click for '{}' on thread {}", code, Thread.currentThread().getName());
            ClickEvent event = new ClickEvent();
            event.setShortCode(code);
            event.setClickedAt(clickedAt);
            event.setReferrer(truncate(referrer, 1000));
            event.setUserAgent(truncate(userAgent, 500));
            clickRepo.save(event);
        } catch (Exception e) {
            log.warn("Could not record click for '{}': {}", code, e.getMessage());
        }
    }
    @Transactional(readOnly = true)
public StatsResponse stats(String code, AuthUser user) {
    UrlMapping mapping = urlRepo.findByShortCode(code)
            .orElseThrow(() -> new NotFoundException(code));
    Long owner = mapping.getUserId();
    if (owner != null && (user == null || !owner.equals(user.id()))) {
        throw new NotFoundException(code);   // owned by someone else: pretend it doesn't exist
    }
    long total = clickRepo.countByShortCode(code);
    List<DailyClicks> perDay = clickRepo.clicksPerDay(code).stream()
            .map(row -> new DailyClicks(row.getDay(), row.getClicks()))
            .toList();
    return new StatsResponse(code, total, perDay);
}
    @Transactional(readOnly = true)
public Map<String, Long> totalsFor(Collection<String> codes) {
    if (codes.isEmpty()) {
        return Map.of();
    }
    return clickRepo.countByShortCodes(codes).stream()
            .collect(Collectors.toMap(
                    ClickEventRepository.ClickCountView::getShortCode,
                    ClickEventRepository.ClickCountView::getTotal));
}
    @Transactional(readOnly = true)
    public StatsResponse stats(String code) {
        if (!urlRepo.existsByShortCode(code)) {
            throw new NotFoundException(code);
        }
        long total = clickRepo.countByShortCode(code);
        List<DailyClicks> perDay = clickRepo.clicksPerDay(code).stream()
                .map(row -> new DailyClicks(row.getDay(), row.getClicks()))
                .toList();
        return new StatsResponse(code, total, perDay);
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}