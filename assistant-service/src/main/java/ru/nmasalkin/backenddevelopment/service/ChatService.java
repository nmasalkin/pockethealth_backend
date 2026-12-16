package ru.nmasalkin.backenddevelopment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ru.nmasalkin.backenddevelopment.dto.ChatHistoryResponse;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ChatService {
    private final AssistantClient client;
    private final HistoryStore history;

    public String askGpt(UUID userId, String authorization, String question) {
        if (question == null || question.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        client.verifyContext(userId, authorization);
        String answer = client.complete(question);
        history.append(userId, question, answer);
        return answer;
    }

    public ChatHistoryResponse getChatHistory(UUID userId) {
        return history.read(userId);
    }
}
