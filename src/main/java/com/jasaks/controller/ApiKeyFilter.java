package com.jasaks.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Rejects API requests that do not carry the service's API key.
 *
 * <p>The key is read from the API_KEY environment variable and must be
 * sent in the X-API-Key header. When no key is configured (local runs
 * and tests) the check is switched off.
 */
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    /** Header that carries the API key. */
    private static final String API_KEY_HEADER = "X-API-Key";

    /** The expected key, or an empty string when the check is off. */
    private final String apiKey;

    /**
     * Creates the filter.
     *
     * @param apiKey the expected key; empty switches the check off
     */
    public ApiKeyFilter(@Value("${API_KEY:}") final String apiKey) {
        super();
        this.apiKey = apiKey;
    }

    /**
     * Skips requests that do not need a key: everything when no key is
     * configured, anything outside /api/, and CORS preflight requests
     * (browsers send those without custom headers).
     *
     * @param request the incoming request
     * @return true when the request should not be checked
     */
    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        return apiKey.isBlank()
                || !request.getRequestURI().startsWith("/api/")
                || "OPTIONS".equals(request.getMethod());
    }

    /**
     * Lets the request through if its key matches, otherwise answers 401.
     *
     * @param request the incoming request
     * @param response the outgoing response
     * @param chain the rest of the filter chain
     * @throws ServletException if a later filter or the controller fails
     * @throws IOException if reading or writing the request fails
     */
    @Override
    protected void doFilterInternal(final HttpServletRequest request,
            final HttpServletResponse response, final FilterChain chain)
            throws ServletException, IOException {
        final String sent = request.getHeader(API_KEY_HEADER);
        if (sent != null && MessageDigest.isEqual(
                sent.getBytes(StandardCharsets.UTF_8),
                apiKey.getBytes(StandardCharsets.UTF_8))) {
            chain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"type\":\"about:blank\","
                + "\"title\":\"Unauthorized\",\"status\":401,"
                + "\"detail\":\"Missing or invalid API key\"}");
    }
}
