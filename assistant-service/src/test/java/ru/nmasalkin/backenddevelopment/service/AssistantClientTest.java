package ru.nmasalkin.backenddevelopment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AssistantClientTest {
    private final ObjectMapper json = new ObjectMapper();
    private final UUID user = UUID.randomUUID();
    private final AtomicReference<String> coreHeader = new AtomicReference<>();
    private final AtomicReference<String> llmHeader = new AtomicReference<>();
    private final AtomicReference<String> llmBody = new AtomicReference<>();
    private HttpServer server;
    private AssistantClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        server.createContext("/internal/assistant/context", exchange -> {
            coreHeader.set(exchange.getRequestHeaders().getFirst("Authorization") + "/"
                    + exchange.getRequestHeaders().getFirst("X-Internal-Token"));
            byte[] body = json.writeValueAsBytes(new AssistantClient.Context(user));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.createContext("/completion", exchange -> {
            llmHeader.set(exchange.getRequestHeaders().getFirst("Authorization") + "/"
                    + exchange.getRequestHeaders().getFirst("X-Internal-Token"));
            llmBody.set(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            var body = json.readTree("""
                    {"result":{"alternatives":[{"message":{"text":"Готово"}}]}}
                    """);
            var bytes = json.writeValueAsBytes(body);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        client = new AssistantClient(base, "internal-test", 2000, base + "/completion", "llm-test", "example", 2000);
    }

    @AfterEach
    void stop() { server.stop(0); }

    @Test
    void noCredentialsLeakAcrossRestClientsAndJsonRoundTrips() throws Exception {
        client.verifyContext(user, "Bearer test");
        assertEquals("Bearer test/internal-test", coreHeader.get());
        String question = "Символы: \"\\ и перенос\nстроки";
        assertEquals("Готово", client.complete(question));
        assertEquals("Api-Key llm-test/null", llmHeader.get());
        assertEquals(question, json.readTree(llmBody.get()).at("/messages/1/text").asText());
        assertFalse(llmBody.get().contains(user.toString()));
    }

    @Test
    void rejectsContextForDifferentUser() {
        var failure = assertThrows(ResponseStatusException.class,
                () -> client.verifyContext(UUID.randomUUID(), "Bearer test"));
        assertEquals(403, failure.getStatusCode().value());
        assertNull(llmBody.get());
    }
}
