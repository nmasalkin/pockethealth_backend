package ru.nmasalkin.backenddevelopment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.nmasalkin.backenddevelopment.entity.KnowledgeBase;

import java.util.UUID;

public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBase, UUID> {
}
