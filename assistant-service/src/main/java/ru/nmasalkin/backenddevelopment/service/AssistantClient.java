package ru.nmasalkin.backenddevelopment.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class AssistantClient {
    private static final String SYSTEM = """
            Ты информационный помощник PocketHealth. Отвечай по-русски, кратко и понятно.
            Давай общую справочную информацию о здоровье и помогай подготовить вопросы врачу.
            Не ставь диагноз, не назначай и не меняй лечение, дозировки или режим приёма лекарств.
            Если информации недостаточно, скажи об этом и не выдумывай факты.
            При признаках неотложного состояния посоветуй немедленно обратиться в местную экстренную службу.
            Не проси персональных данных и напомни, что ответ не заменяет консультацию врача.
            """;
    private final RestClient core;
    private final RestClient proxyApi;
    private final String model;
    private final URI endpoint;

    public AssistantClient(@Value("${core.url}") String coreUrl,
                           @Value("${internal.token}") String token,
                           @Value("${core.timeout-ms}") int coreTimeout,
                           @Value("${proxyapi.url}") String endpoint,
                           @Value("${proxyapi.key}") String apiKey,
                           @Value("${proxyapi.model}") String model,
                           @Value("${proxyapi.timeout-ms}") int llmTimeout) {
        if (apiKey.isBlank()) throw new IllegalArgumentException("ProxyAPI key is not configured");
        this.model = model;
        this.endpoint = URI.create(endpoint);
        this.core = builder(coreTimeout).baseUrl(coreUrl).defaultHeader("X-Internal-Token", token).build();
        this.proxyApi = builder(llmTimeout)
                .defaultHeaders(headers -> headers.setBearerAuth(apiKey))
                .build();
    }

    private static RestClient.Builder builder(int timeout) {
        if (timeout <= 0) throw new IllegalArgumentException("Invalid timeout");
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Math.min(timeout, 5000));
        factory.setReadTimeout(timeout);
        return RestClient.builder().requestFactory(factory);
    }

    record Context(UUID userId) {}

    public void verifyContext(UUID userId, String authorization) {
        try {
            var context = core.get().uri("/internal/assistant/context")
                    .header(HttpHeaders.AUTHORIZATION, authorization).retrieve().body(Context.class);
            if (context == null || !userId.equals(context.userId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN);
            }
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 401) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    public String complete(String question) {
        var payload = Map.of("model", model, "stream", false,
                "messages", List.of(Map.of("role", "system", "content", SYSTEM),
                        Map.of("role", "user", "content", question)));
        try {
            var response = proxyApi.post().uri(endpoint).contentType(MediaType.APPLICATION_JSON)
                    .body(payload).retrieve().toEntity(JsonNode.class);
            var body = response.getBody();
            if (response.getStatusCode().is2xxSuccessful() && body != null) {
                var content = body.at("/choices/0/message/content");
                if (content.isTextual() && !content.textValue().isBlank()) return content.textValue();
            }
        } catch (RestClientException ignored) {
            // HTTP response bodies or transport errors may contain private information.
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }
}
