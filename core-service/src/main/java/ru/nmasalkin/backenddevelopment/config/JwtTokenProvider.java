package ru.nmasalkin.backenddevelopment.config;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import ru.nmasalkin.backenddevelopment.entity.User;

import java.util.Date;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access.expiration}")
    private long accessTokenValidity;

    @Value("${jwt.refresh.expiration}")
    private long refreshTokenValidity;

    private Algorithm algorithm;

    @PostConstruct
    public void init() {
        if (secret.length() < 32) throw new IllegalStateException("JWT key too short");
        algorithm = Algorithm.HMAC256(secret);
    }

    public String generateAccessToken(User user) {
        return JWT.create()
                .withSubject(user.getEmail())
                .withClaim("type", "access")
                .withClaim("userId", user.getId().toString())
                .withExpiresAt(new Date(System.currentTimeMillis() + accessTokenValidity))
                .sign(algorithm);
    }

    public String generateRefreshToken(User user) {
        return JWT.create()
                .withSubject(user.getEmail())
                .withClaim("type", "refresh")
                .withExpiresAt(new Date(System.currentTimeMillis() + refreshTokenValidity))
                .sign(algorithm);
    }

    public Authentication getAuthentication(String token) {
        DecodedJWT decoded = JWT.require(algorithm).build().verify(token);
        String email = decoded.getSubject();
        return new UsernamePasswordAuthenticationToken(email, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }

    public boolean isValidToken(String token) {
        return isValid(token, false);
    }

    public boolean isRefreshToken(String token) {
        return isValid(token, true);
    }

    private boolean isValid(String token, boolean refresh) {
        if (token == null || token.isBlank()) return false;
        try {
            DecodedJWT jwt = JWT.require(algorithm).withClaimPresence("exp").build().verify(token);
            if (jwt.getSubject() == null || jwt.getSubject().isBlank()) return false;
            String type = jwt.getClaim("type").asString();
            // The previous version identified access tokens only by their userId.
            if (refresh) return jwt.getClaim("userId").isMissing() && (type == null || "refresh".equals(type));
            if (type != null && !"access".equals(type)) return false;
            String id = jwt.getClaim("userId").asString();
            if (id == null) return false;
            java.util.UUID.fromString(id);
            return true;
        } catch (JWTVerificationException | IllegalArgumentException e) {
            return false;
        }
    }

    public String getEmailFromToken(String token) {
        DecodedJWT decoded = JWT.require(algorithm).build().verify(token);
        return decoded.getSubject();
    }
}
