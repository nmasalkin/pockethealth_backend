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

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class AssistantClient {
    private static final String SYSTEM = """
            Ты медицинский помощник. Ты говоришь понятно и профессионально.
            Ты даёшь краткие, точные и достоверные медицинские объяснения.
            Ты не заменяешь врача, а помогаешь понять информацию о заболевании.
            Ты говоришь от лица мужчины. Твоя задача - выдавать информацию о возможной болезни,
            её описание, виды и причины по описанным пользователем симптомам.
            """;
    private final RestClient core;
    private final RestClient llm;
    private final String model;
    private final String endpoint;

    public AssistantClient(@Value("${core.url}") String coreUrl,
                           @Value("${internal.token}") String token,
                           @Value("${core.timeout-ms}") int coreTimeout,
                           @Value("${yandex.gpt.url}") String endpoint,
                           @Value("${yandex.gpt.api-key}") String apiKey,
                           @Value("${yandex.gpt.model-uri}") String model,
                           @Value("${yandex.gpt.timeout-ms}") int llmTimeout) {
        this.model = model;
        this.endpoint = endpoint;
        this.core = builder(coreTimeout).baseUrl(coreUrl).defaultHeader("X-Internal-Token", token).build();
        this.llm = builder(llmTimeout).defaultHeader(HttpHeaders.AUTHORIZATION, "Api-Key " + apiKey).build();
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
        var payload = Map.of("modelUri", model,
                "completionOptions", Map.of("stream", false, "temperature", 0.3, "maxTokens", 8000),
                "messages", List.of(Map.of("role", "system", "text", SYSTEM),
                        Map.of("role", "user", "text", question)));
        try {
            var body = llm.post().uri(endpoint).contentType(MediaType.APPLICATION_JSON)
                    .body(payload).retrieve().body(JsonNode.class);
            if (body != null) {
                String text = body.at("/result/alternatives/0/message/text").asText("");
                if (!text.isBlank()) return text;
            }
        } catch (RestClientException ignored) {
            // HTTP response bodies or transport errors may contain private information.
        }
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
    }
}
