package com.mukunthan.urlshortener.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.rate-limit.enabled=false")   // the limiter has its own test
class ApiIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    StringRedisTemplate redisTemplate;

    private boolean isCached(String code) {
        return Boolean.TRUE.equals(redisTemplate.hasKey("url:" + code));
    }

    private void awaitTotalClicks(String code, String token, int expected) throws Exception {
        long deadline = System.currentTimeMillis() + 5000;
        String body = "";
        while (System.currentTimeMillis() < deadline) {
            body = send("GET", "/api/stats/" + code, null, token).body();
            if (body.contains("\"totalClicks\":" + expected)) {
                return;
            }
            Thread.sleep(100);       // clicks are saved asynchronously, so give them a moment
        }
        fail("Expected " + expected + " click(s) but the last stats were: " + body);
    }

    @Test
    void ownerCanCreateRedirectTrackListAndDeleteALink() throws Exception {
        String token = register("owner@example.com");

        HttpResponse<String> created = send("POST", "/api/shorten",
                "{\"url\":\"https://example.com/page\",\"alias\":\"my-site\"}", token);
        assertEquals(201, created.statusCode());
        assertTrue(created.body().contains("/my-site"));

        HttpResponse<String> redirect = send("GET", "/my-site", null, null);
        assertEquals(302, redirect.statusCode());
        assertEquals("https://example.com/page", redirect.headers().firstValue("Location").orElse(""));

        awaitTotalClicks("my-site", token, 1);

        HttpResponse<String> list = send("GET", "/api/links", null, token);
        assertEquals(200, list.statusCode());
        assertTrue(list.body().contains("\"shortCode\":\"my-site\""));
        assertTrue(list.body().contains("\"totalClicks\":1"));

        assertEquals(204, send("DELETE", "/api/links/my-site", null, token).statusCode());
        assertEquals(404, send("GET", "/my-site", null, null).statusCode());
        assertFalse(isCached("my-site"), "deleting a link must also clear it from the cache");
    }

    @Test
    void firstRedirectFillsTheRedisCache() throws Exception {
        assertEquals(201, send("POST", "/api/shorten",
                "{\"url\":\"https://example.com/cached\",\"alias\":\"cache-me\"}", null).statusCode());
        assertFalse(isCached("cache-me"));

        assertEquals(302, send("GET", "/cache-me", null, null).statusCode());

        assertTrue(isCached("cache-me"));
    }

    @Test
    void invalidInputIsRejected() throws Exception {
        assertEquals(400, send("POST", "/api/shorten", "{\"url\":\"hello\"}", null).statusCode());
        assertEquals(400, send("POST", "/api/shorten", "{\"url\":\"javascript:alert(1)\"}", null).statusCode());
        assertEquals(404, send("GET", "/does-not-exist", null, null).statusCode());
    }

    @Test
    void authenticationRules() throws Exception {
        register("dup@example.com");

        assertEquals(400, send("POST", "/api/auth/register",
                "{\"email\":\"dup@example.com\",\"password\":\"password123\"}", null).statusCode());
        assertEquals(401, send("POST", "/api/auth/login",
                "{\"email\":\"dup@example.com\",\"password\":\"wrong-password\"}", null).statusCode());
        assertEquals(401, send("GET", "/api/links", null, null).statusCode());
        assertEquals(401, send("GET", "/api/links", null, "garbage.token.value").statusCode());
    }

    @Test
    void usersCannotSeeOrDeleteEachOthersLinks() throws Exception {
        String alice = register("alice@example.com");
        String bob = register("bob@example.com");
        assertEquals(201, send("POST", "/api/shorten",
                "{\"url\":\"https://example.com/private\",\"alias\":\"alice-link\"}", alice).statusCode());

        assertEquals(404, send("GET", "/api/stats/alice-link", null, null).statusCode());
        assertEquals(404, send("GET", "/api/stats/alice-link", null, bob).statusCode());
        assertEquals(404, send("DELETE", "/api/links/alice-link", null, bob).statusCode());
        assertFalse(send("GET", "/api/links", null, bob).body().contains("alice-link"));

        assertEquals(200, send("GET", "/api/stats/alice-link", null, alice).statusCode());
        assertEquals(302, send("GET", "/alice-link", null, null).statusCode());   // redirects stay public
    }
}