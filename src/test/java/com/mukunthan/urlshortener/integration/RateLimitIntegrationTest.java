package com.mukunthan.urlshortener.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.rate-limit.enabled=true",
                "app.rate-limit.capacity=3",
                "app.rate-limit.refill-per-second=0.001"   // practically no refill during the test
        })
class RateLimitIntegrationTest extends AbstractIntegrationTest {

    @Test
    void blocksRequestsOnceTheBucketIsEmpty() throws Exception {
        // an unknown code returns 404, which is enough to pass through the limiter
        for (int i = 0; i < 3; i++) {
            assertEquals(404, send("GET", "/nothing-here", null, null).statusCode());
        }

        HttpResponse<String> blocked = send("GET", "/nothing-here", null, null);

        assertEquals(429, blocked.statusCode());
        assertTrue(blocked.headers().firstValue("Retry-After").isPresent());
        assertTrue(blocked.body().contains("Too many requests"));
    }
}