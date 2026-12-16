package ru.nmasalkin.backenddevelopment.controller;

import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ru.nmasalkin.backenddevelopment.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/** No client-supplied user id; only verified identities may access this endpoint. */
@Hidden
@RestController
public class AssistantContextController {
    private final UserRepository users;
    private final byte[] token;

    public AssistantContextController(UserRepository users, @Value("${internal.token}") String token,
                                      @Value("${jwt.secret}") String jwt) {
        if (token.length() < 32 || token.equals(jwt)) throw new IllegalStateException("Use a separate internal token");
        this.users = users;
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    public record Context(UUID userId) {}

    @GetMapping("/internal/assistant/context")
    public Context context(Authentication caller,
                           @RequestHeader(value = "X-Internal-Token", defaultValue = "") String supplied) {
        if (!MessageDigest.isEqual(token, supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        // The current AI contract needs identity, not a medical record or email.
        return users.findByEmail(caller.getName())
                .map(user -> new Context(user.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
}
