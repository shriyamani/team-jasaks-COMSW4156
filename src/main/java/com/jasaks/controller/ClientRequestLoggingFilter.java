package com.jasaks.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Logs every API request together with the client instance that sent it.
 *
 * <p>Each client instance identifies itself with the X-Client-ID header.
 * Writing that ID next to the method, path and response status lets us
 * tell apart requests from different client instances in the service
 * logs. Requests without the header are logged as {@code client=none}.
 */
@Component
public class ClientRequestLoggingFilter extends OncePerRequestFilter {

    /** Header that identifies the calling client instance. */
    private static final String CLIENT_HEADER = "X-Client-ID";

    /** Logger for per-request client lines. */
    private static final Logger LOG =
            LoggerFactory.getLogger(ClientRequestLoggingFilter.class);

    /**
     * Skips everything that is not an API call (static files, etc.).
     *
     * @param request the incoming request
     * @return true when the request is not under /api/
     */
    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    /**
     * Runs the request, then logs its client ID, method, path and status.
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
        try {
            chain.doFilter(request, response);
        } finally {
            if (LOG.isInfoEnabled()) {
                final String header = request.getHeader(CLIENT_HEADER);
                final String clientId = header == null
                        ? "none"
                        : header.replaceAll("[\\r\\n]", "_");
                LOG.info("client={} {} {} -> {}", clientId,
                        request.getMethod(), request.getRequestURI(),
                        response.getStatus());
            }
        }
    }
}
