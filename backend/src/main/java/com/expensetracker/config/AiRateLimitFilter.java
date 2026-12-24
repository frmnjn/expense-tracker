package com.expensetracker.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Membatasi endpoint yang memicu analisis AI / polling email dengan AI.
 * Dijalankan setelah AccessCodeFilter agar hanya request terautentikasi yang dihitung.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class AiRateLimitFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(AiRateLimitFilter.class);

    private final AiRequestRateLimiter rateLimiter;

    public AiRateLimitFilter(AiRequestRateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isAiTrigger(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long retryAfter = rateLimiter.tryAcquire(AccessCodeFilter.clientKey(request));
        if (retryAfter > 0) {
            LOGGER.warn("AI rate limit exceeded: path={} retry_after_s={}",
                    request.getRequestURI(), retryAfter);
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(retryAfter));
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(
                    "{\"success\":false,\"message\":\"Terlalu banyak permintaan AI. Coba lagi nanti.\"}");
            return;
        }
        filterChain.doFilter(request, response);
    }

    static boolean isAiTrigger(HttpServletRequest request) {
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String path = request.getRequestURI();
        if (path.equals("/invoices") || path.equals("/voice-notes") || path.equals("/email-imports/poll")) {
            return true;
        }
        return path.matches("^/(invoices|voice-notes|email-imports)/[^/]+/retry$");
    }
}
