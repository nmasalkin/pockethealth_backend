package ru.nmasalkin.backenddevelopment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.nmasalkin.backenddevelopment.dto.ChatHistoryResponse;
import ru.nmasalkin.backenddevelopment.dto.ChatMessage;
import ru.nmasalkin.backenddevelopment.dto.MessageContent;
import ru.nmasalkin.backenddevelopment.entity.ChatHistory;
import ru.nmasalkin.backenddevelopment.repository.ChatHistoryRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class HistoryStore {
    private final ChatHistoryRepository histories;
    private final JdbcTemplate db;

    @Transactional(readOnly = true)
    public ChatHistoryResponse read(UUID userId) {
        var history = histories.findByUserId(userId);
        return new ChatHistoryResponse(history == null ? List.of() : history.getMessages());
    }

    @Transactional
    public void append(UUID userId, String question, String answer) {
        // Serialize first insert and subsequent updates, even on legacy tables
        // without a unique constraint. Do not hold this lock during the LLM call.
        db.query("SELECT pg_advisory_xact_lock(?)", (RowCallbackHandler) rs -> {},
                userId.getMostSignificantBits() ^ userId.getLeastSignificantBits());
        var history = histories.findByUserId(userId);
        if (history == null) {
            history = new ChatHistory();
            history.setUserId(userId);
            history.setMessages(List.of());
        }
        var messages = new ArrayList<>(history.getMessages());
        messages.add(new ChatMessage(new MessageContent(question), new MessageContent(answer)));
        history.setMessages(new ArrayList<>(messages.subList(Math.max(0, messages.size() - 20), messages.size())));
        histories.save(history);
    }
}
