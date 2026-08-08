package com.achlys20.LifeLog.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

// Protects every /api/** endpoint with a single static key sent as the
// X-API-Key header. This is a personal single-user app, so a static key is the
// right amount of security — no sessions, no JWT, no user table.
//
// Behaviour:
//  - Only applies to /api/** paths; the Telegram webhook lives under /webhook
//    and is secured separately by its own secret token.
//  - OPTIONS (CORS preflight) passes through untouched, otherwise browsers can't
//    make the cross-origin request that carries the key.
//  - If api.key is blank, every request is allowed — convenient for local dev,
//    and a loud warning is logged so you can't miss it before publishing.
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyFilter.class);

    private final String apiKey;

    public ApiKeyFilter(@Value("${api.key:}") String apiKey) {
        this.apiKey = apiKey;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        if (apiKey == null || apiKey.isBlank()) {
            log.warn("api.key is not set — /api/** is unprotected. Set DASHBOARD_API_KEY in .env before publishing.");
            chain.doFilter(request, response);
            return;
        }

        String provided = request.getHeader("X-API-Key");
        if (!apiKey.equals(provided)) {
            log.warn("Rejected /api request with missing or invalid X-API-Key from {}", request.getRemoteAddr());
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            return;
        }

        chain.doFilter(request, response);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Only guard /api/**; and let CORS preflight (OPTIONS) through untouched
        // so the browser can complete the handshake before sending the real
        // request that carries the X-API-Key header.
        return !request.getRequestURI().startsWith("/api/")
                || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }
}
