package ru.nmasalkin.backenddevelopment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.nmasalkin.backenddevelopment.entity.ChatHistory;

import java.util.UUID;

public interface ChatHistoryRepository extends JpaRepository<ChatHistory, UUID> {
    ChatHistory findByUserId(UUID userId);
}
