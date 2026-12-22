package com.ssafy.bu0305.config;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.server.PathContainer.PathSegment;
import org.springframework.http.server.RequestPath;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class CrossSiteRequestFilter extends OncePerRequestFilter {

    private static final Set<String> READ_ONLY = Set.of("GET", "HEAD", "OPTIONS");
    private final boolean allowDevOrigin;

    public CrossSiteRequestFilter(@Value("${enjoytrip.web.allow-dev-origin:true}") boolean allowDevOrigin) {
        this.allowDevOrigin = allowDevOrigin;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (READ_ONLY.contains(request.getMethod())) {
            return true;
        }
        return RequestPath.parse(request.getRequestURI(), request.getContextPath()).pathWithinApplication()
                .elements().stream().filter(PathSegment.class::isInstance).map(PathSegment.class::cast)
                .findFirst().filter(segment -> "api".equals(segment.valueToMatch())).isEmpty();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String site = request.getHeader("Sec-Fetch-Site");
        String origin = request.getHeader("Origin");
        if ("cross-site".equalsIgnoreCase(site) || "same-site".equalsIgnoreCase(site)
                || (site == null && origin != null && !allowedOrigin(request, origin))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("{\"message\":\"다른 출처의 요청은 허용되지 않아요.\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean allowedOrigin(HttpServletRequest request, String origin) {
        if (allowDevOrigin && "http://localhost:5173".equals(origin)) {
            return true;
        }
        try {
            URI uri = URI.create(origin);
            if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                    || uri.getRawFragment() != null || !uri.getRawPath().isEmpty()
                    || !request.getScheme().equalsIgnoreCase(uri.getScheme())
                    || !request.getServerName().equalsIgnoreCase(uri.getHost())) {
                return false;
            }
            int port = uri.getPort() != -1 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
            return port == request.getServerPort();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
