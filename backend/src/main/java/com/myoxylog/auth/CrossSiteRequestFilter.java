package com.myoxylog.auth;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Refuses API requests that would change something (anything but GET/HEAD/OPTIONS) when the browser
 * says they come from another site (CSRF). Browsers mark every request with {@code Sec-Fetch-Site};
 * only {@code same-origin} (our own pages) and {@code none} (typed by the user) may change data.
 * When that header is missing (older browsers), the {@code Origin} header, if any, must be this
 * server. Requests with neither header (not from a browser page) are let through.
 */
class CrossSiteRequestFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final Set<String> ALLOWED_FETCH_SITES = Set.of("same-origin", "none");
    private static final String REFUSED = "{\"message\":\"이 화면에서는 할 수 없어요. 앱을 다시 열어 주세요.\"}";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SAFE_METHODS.contains(request.getMethod()) || !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isCrossSite(request)) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.getWriter().write(REFUSED);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean isCrossSite(HttpServletRequest request) {
        String fetchSite = request.getHeader("Sec-Fetch-Site");
        if (fetchSite != null) {
            // Set by the browser itself; a page cannot fake it.
            return !ALLOWED_FETCH_SITES.contains(fetchSite.trim().toLowerCase(Locale.ROOT));
        }
        String origin = request.getHeader("Origin");
        return origin != null && !isThisServer(origin, request);
    }

    /**
     * The Origin's host must be the Host the browser sent (or the one a proxy forwarded). The port is
     * compared only when the Host header names one, so a proxy that ends HTTPS still matches.
     */
    private static boolean isThisServer(String origin, HttpServletRequest request) {
        URI uri;
        try {
            uri = URI.create(origin.trim());
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (uri.getHost() == null || uri.getScheme() == null) {
            return false; // "null" (sandboxed page, file://...) is never us
        }
        String originHost = uri.getHost().toLowerCase(Locale.ROOT);
        int originPort = uri.getPort() != -1 ? uri.getPort() : "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
        return matches(request.getHeader("Host"), originHost, originPort)
                || matches(request.getHeader("X-Forwarded-Host"), originHost, originPort);
    }

    private static boolean matches(String hostHeader, String originHost, int originPort) {
        if (hostHeader == null || hostHeader.isBlank()) {
            return false;
        }
        URI host;
        try {
            host = URI.create("http://" + hostHeader.split(",")[0].trim());
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (host.getHost() == null || !host.getHost().toLowerCase(Locale.ROOT).equals(originHost)) {
            return false;
        }
        return host.getPort() == -1 || host.getPort() == originPort;
    }
}
