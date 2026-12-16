package ru.nmasalkin.backenddevelopment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.nmasalkin.backenddevelopment.entity.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);
    Optional<User> findUserById(UUID id);
}
