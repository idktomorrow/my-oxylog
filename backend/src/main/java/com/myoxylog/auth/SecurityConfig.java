package com.myoxylog.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.LogoutFilter;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, LoginSessions sessions, SessionCookies cookies)
            throws Exception {
        return http
                // No CSRF tokens: CrossSiteRequestFilter refuses changes asked for by other sites
                // (Sec-Fetch-Site / Origin), on top of the SameSite=Lax cookie. Body-less posts such
                // as the demo button need this. No HttpSession: login state lives in login_session.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(c -> c.disable())
                .addFilterBefore(new CrossSiteRequestFilter(), LogoutFilter.class)
                .addFilterAfter(new SessionCookieAuthenticationFilter(sessions, cookies), CrossSiteRequestFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/login", "/api/logout", "/api/demo", "/api/demo/login").permitAll()
                        // Google sends the admin back here; the one-time state is checked instead of a login.
                        .requestMatchers("/api/backup/google/callback").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll()) // the React app's static files
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    /** Stores passwords as bcrypt hashes (prefixed with {bcrypt} so the algorithm can change later). */
    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
