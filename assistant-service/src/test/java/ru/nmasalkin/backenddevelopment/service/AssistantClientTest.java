package ru.nmasalkin.backenddevelopment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class AssistantClientTest {
    private static final String MODEL = "openai/gpt-6-luna-healthcare";
    private static final String PROXYAPI_PATH = "/v1/chat/completions";
    private static final String SUCCESS = """
            {"choices":[{"message":{"role":"assistant","content":"Готово"}}]}
            """;

    private final ObjectMapper json = new ObjectMapper();
    private final UUID user = UUID.randomUUID();
    private final AtomicReference<String> coreHeader = new AtomicReference<>();
    private final AtomicReference<ObservedRequest> request = new AtomicReference<>();
    private volatile MockResponse upstream = new MockResponse(200, SUCCESS);
    private HttpServer server;
    private AssistantClient client;

    record MockResponse(int status, String body) {}

    record ObservedRequest(String method, String path, String contentType, String authorization,
                           String internalToken, String body) {}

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
        server.createContext(PROXYAPI_PATH, exchange -> {
            var headers = exchange.getRequestHeaders();
            request.set(new ObservedRequest(exchange.getRequestMethod(), exchange.getRequestURI().toString(),
                    headers.getFirst("Content-Type"), headers.getFirst("Authorization"),
                    headers.getFirst("X-Internal-Token"),
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
            MockResponse response = upstream;
            byte[] payload = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(response.status(), payload.length);
            exchange.getResponseBody().write(payload);
            exchange.close();
        });
        server.start();
        client = new AssistantClient(base, "internal-test", 2000, base + PROXYAPI_PATH, "proxy-test", MODEL, 2000);
    }

    @AfterEach
    void stop() { server.stop(0); }

    @Test
    void proxyApiChatCompletionsRoundTripsJsonWithoutLeakingCoreCredentials() throws Exception {
        client.verifyContext(user, "Bearer user-test");
        assertEquals("Bearer user-test/internal-test", coreHeader.get());

        String question = "Символы: \"\\ и перенос\nстроки";
        assertEquals("Готово", client.complete(question));

        var sent = request.get();
        assertEquals("POST", sent.method());
        assertEquals(PROXYAPI_PATH, sent.path());
        assertTrue(sent.contentType().startsWith("application/json"));
        assertEquals("Bearer proxy-test", sent.authorization());
        assertNull(sent.internalToken());
        assertFalse(sent.body().contains(user.toString()));
        assertFalse(sent.body().contains("user-test") || sent.body().contains("internal-test"));

        var payload = json.readTree(sent.body());
        assertEquals(MODEL, payload.path("model").asText());
        assertTrue(payload.path("stream").isBoolean());
        assertFalse(payload.path("stream").asBoolean());
        assertEquals(2, payload.path("messages").size());
        assertEquals("system", payload.at("/messages/0/role").asText());
        assertTrue(payload.at("/messages/0/content").asText().contains("Не ставь диагноз"));
        assertEquals("user", payload.at("/messages/1/role").asText());
        assertEquals(question, payload.at("/messages/1/content").asText());
        assertFalse(payload.has("modelUri") || payload.has("completionOptions"));
    }

    @Test
    void rejectsContextForDifferentUser() {
        var failure = assertThrows(ResponseStatusException.class,
                () -> client.verifyContext(UUID.randomUUID(), "Bearer user-test"));
        assertEquals(403, failure.getStatusCode().value());
        assertNull(request.get());
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 429, 503})
    void upstreamErrorsAreSanitized(int status) {
        upstream = new MockResponse(status, "{\"error\":{\"message\":\"private diagnostic\"}}");
        assertBadGateway();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "invalid JSON: private diagnostic",
            "{\"choices\":[]}",
            "{\"choices\":[{\"message\":{\"content\":\"   \"}}]}",
            "{\"choices\":[{\"message\":{\"content\":null}}]}",
            "{\"choices\":[{\"message\":{\"content\":false}}]}"
    })
    void invalidSuccessfulResponsesAreNotReturnedAsChatMessages(String body) {
        upstream = new MockResponse(200, body);
        assertBadGateway();
    }

    private void assertBadGateway() {
        var failure = assertThrows(ResponseStatusException.class, () -> client.complete("Synthetic question"));
        assertEquals(502, failure.getStatusCode().value());
        assertNull(failure.getCause());
        assertNull(failure.getReason());
    }
}
