package com.mukunthan.urlshortener.dto;

import java.util.List;

public record StatsResponse(String shortCode, long totalClicks, List<DailyClicks> clicksPerDay) {
}