package com.myoxylog.auth;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Logs the request in from the session cookie, and extends the session on every use. */
class SessionCookieAuthenticationFilter extends OncePerRequestFilter {

    private final LoginSessions sessions;
    private final SessionCookies cookies;

    SessionCookieAuthenticationFilter(LoginSessions sessions, SessionCookies cookies) {
        this.sessions = sessions;
        this.cookies = cookies;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        cookies.read(request).ifPresent(token -> sessions.use(token).ifPresentOrElse(
                user -> {
                    var authority = new SimpleGrantedAuthority("ROLE_" + user.role().name());
                    var authentication = new UsernamePasswordAuthenticationToken(user, null, List.of(authority));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    cookies.write(response, token);
                },
                () -> cookies.clear(response)));
        chain.doFilter(request, response);
    }
}
