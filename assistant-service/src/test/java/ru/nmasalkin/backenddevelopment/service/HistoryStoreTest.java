package ru.nmasalkin.backenddevelopment.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.nmasalkin.backenddevelopment.entity.ChatHistory;
import ru.nmasalkin.backenddevelopment.repository.ChatHistoryRepository;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HistoryStoreTest {
    @Test
    void emptyHistoryIsAListAndOnlyLastTwentyPairsRemain() {
        var repo = mock(ChatHistoryRepository.class);
        var history = new HistoryStore(repo, mock(JdbcTemplate.class));
        UUID owner = UUID.randomUUID();
        var state = new AtomicReference<ChatHistory>();
        when(repo.findByUserId(owner)).thenAnswer(i -> state.get());
        when(repo.save(any())).thenAnswer(i -> {
            state.set(i.getArgument(0));
            return state.get();
        });
        assertTrue(history.read(owner).getMessages().isEmpty());
        for (int i = 0; i < 21; i++) history.append(owner, "question" + i, "answer" + i);
        var messages = history.read(owner).getMessages();
        assertEquals(20, messages.size());
        assertEquals("question1", messages.getFirst().getMessage().getText());
        assertEquals("answer20", messages.getLast().getMessage2().getText());
        assertEquals(owner, state.get().getUserId());
        assertTrue(history.read(UUID.randomUUID()).getMessages().isEmpty());
    }
}
