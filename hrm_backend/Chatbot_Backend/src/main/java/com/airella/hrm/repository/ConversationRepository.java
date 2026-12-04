package com.airella.hrm.repository;

import com.airella.hrm.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByIdAndUserId(UUID id, Long userId);

    List<Conversation> findAllByUserIdOrderByUpdatedAtDesc(Long userId);

    boolean existsByIdAndUserId(UUID id, Long userId);

    long deleteByIdAndUserId(UUID id, Long userId);
}
