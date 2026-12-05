package com.mukunthan.urlshortener.ratelimit;

import java.util.List;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.mukunthan.urlshortener.config.RateLimitProperties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
@RequiredArgsConstructor
public class RateLimitInterceptor implements HandlerInterceptor {

    private final StringRedisTemplate redis;
    private final RateLimitProperties props;
    private final DefaultRedisScript<Long> script = buildScript();

    private static DefaultRedisScript<Long> buildScript() {
        DefaultRedisScript<Long> s = new DefaultRedisScript<>();
        s.setLocation(new ClassPathResource("scripts/token_bucket.lua"));
        s.setResultType(Long.class);
        return s;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!props.enabled()) {
            return true;
        }

        String key = "rl:" + request.getRemoteAddr();
        boolean allowed = true;
        try {
            Long result = redis.execute(script, List.of(key),
                    String.valueOf(props.capacity()),
                    String.valueOf(props.refillPerSecond()));
            allowed = (result == null || result != 0L);
        } catch (Exception e) {
            log.warn("Rate limiter unavailable, allowing request: {}", e.getMessage());
        }

        if (!allowed) {
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf((long) Math.ceil(1 / props.refillPerSecond())));
            response.setContentType("application/json");
            response.getWriter().write("{\"error\":\"Too many requests\"}");
            return false;   // stop here: the controller never runs
        }
        return true;        // continue to the controller
    }
}