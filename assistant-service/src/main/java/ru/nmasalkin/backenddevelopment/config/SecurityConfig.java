package ru.nmasalkin.backenddevelopment.config;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.JWTVerifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@Configuration
public class SecurityConfig {
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, @Value("${jwt.secret}") String secret) throws Exception {
        if (secret.length() < 32) throw new IllegalStateException("JWT key too short");
        var verifier = JWT.require(Algorithm.HMAC256(secret)).withClaimPresence("exp")
                .withClaimPresence("sub").withClaimPresence("userId").build();
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health/**", "/swagger-ui/**",
                                "/v3/api-docs/**", "/swagger-ui.html", "/error").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, ex) -> res.setStatus(401)))
                .addFilterBefore(new AccessFilter(verifier), UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    static class AccessFilter extends OncePerRequestFilter {
        private final JWTVerifier verifier;

        AccessFilter(JWTVerifier verifier) {
            this.verifier = verifier;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    var claims = verifier.verify(header.substring(7));
                    String type = claims.getClaim("type").asString();
                    if (type != null && !"access".equals(type)) throw new IllegalArgumentException();
                    UUID id = UUID.fromString(claims.getClaim("userId").asString());
                    SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(id, null, List.of()));
                } catch (JWTVerificationException | IllegalArgumentException | NullPointerException ex) {
                    response.setStatus(401);
                    return;
                }
            }
            chain.doFilter(request, response);
        }
    }
}
