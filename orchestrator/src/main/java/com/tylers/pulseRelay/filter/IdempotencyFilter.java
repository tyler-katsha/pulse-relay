package com.tylers.pulseRelay.filter;

import com.tylers.pulseRelay.dto.CacheResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final String HEADER = "Idempotency-Key";
    private static final String KEY_PREFIX = "idempotency:spring:";
    private static final Duration CACHE_TTL = Duration.ofHours(24);

    private final RedisTemplate<String,Object> redisTemplate;

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if(!"POST".equalsIgnoreCase(request.getMethod())){
            return true;
        }

        return !request.getRequestURI().startsWith("/api/endpoints");
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,@NonNull HttpServletResponse response,@NonNull FilterChain filterChain) throws ServletException, IOException {

        String key = request.getHeader(HEADER);

        if(key == null || key.isBlank()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Missing Idempotency-Key Header\"}");
            return;
        }

        String redisKey = KEY_PREFIX + key.trim();
        Object cached = redisTemplate.opsForValue().get(key);
        if (cached instanceof CacheResponse cachedVal) {
            response.setStatus(cachedVal.status());
            if (cachedVal.contentType() != null) {
                response.setContentType(cachedVal.contentType());
            }
            response.setHeader("X-Idempotent-Replayed", "true");
            response.getOutputStream().write(cachedVal.body());
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        filterChain.doFilter(request,wrapper);

        if (wrapper.getStatus() >= 200 && wrapper.getStatus() < 300) {
            redisTemplate.opsForValue().set(
                    redisKey,
                    new CacheResponse(wrapper.getStatus(), wrapper.getContentType(), wrapper.getContentAsByteArray()),
                    CACHE_TTL
            );
        }

        wrapper.copyBodyToResponse();
    }
}
