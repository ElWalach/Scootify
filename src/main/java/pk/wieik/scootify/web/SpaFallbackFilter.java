package pk.wieik.scootify.web;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.util.Locale;

/**
 * Serves the React SPA for client-side routes. A GET that accepts {@code text/html}, is not under {@code /api/} and
 * has no file extension (e.g. {@code /app/portfel}, {@code /logowanie}, {@code /scootify/}) is forwarded to
 * {@code /index.html}, so deep links still work after a refresh. API calls, static assets and unknown files pass
 * through unchanged.
 */
@WebFilter("/*")
public class SpaFallbackFilter implements Filter {
    static final String INDEX = "/index.html";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (isSpaRoute((HttpServletRequest) request)) {
            request.getRequestDispatcher(INDEX).forward(request, response);
            return;
        }
        chain.doFilter(request, response);
    }

    static boolean isSpaRoute(HttpServletRequest req) {
        if (!"GET".equals(req.getMethod())) return false;
        String accept = req.getHeader("Accept");
        if (accept == null || !accept.toLowerCase(Locale.ROOT).contains("text/html")) return false;

        // Decoded and normalised by the container, like ApiSecurityFilter does.
        String path = req.getServletPath() + (req.getPathInfo() == null ? "" : req.getPathInfo());
        if (path.equals("/api") || path.startsWith("/api/")) return false;
        String lastSegment = path.substring(path.lastIndexOf('/') + 1);
        return !lastSegment.contains(".");
    }
}
