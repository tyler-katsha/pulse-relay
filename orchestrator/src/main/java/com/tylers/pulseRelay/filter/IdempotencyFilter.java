package com.tylers.pulseRelay.filter;

import com.tylers.pulseRelay.dto.CacheResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class IdempotencyFilter extends OncePerRequestFilter {

    private static final String HEADER = "Idempotency-Key";
    private final Map<String, CacheResponse> tempCache = new ConcurrentHashMap<>();

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) throws ServletException {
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

        if(tempCache.containsKey(key)) {
            CacheResponse cachedVal = tempCache.get(key);

            response.setStatus(cachedVal.status());
            response.setContentType(cachedVal.contentType());
            response.getOutputStream().write(cachedVal.body());
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        filterChain.doFilter(request,wrapper);

        if(response.getStatus() >= 200 && response.getStatus() < 300) {
            tempCache.put(key,new CacheResponse(wrapper.getStatus(), wrapper.getContentType(),wrapper.getContentAsByteArray()));
        }

        wrapper.copyBodyToResponse();
    }
}
