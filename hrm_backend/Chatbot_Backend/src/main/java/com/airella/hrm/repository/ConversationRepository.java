package com.airella.hrm.repository;

import com.airella.hrm.entity.Conversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository
        extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByIdAndUserIdAndUserRole(
            UUID id,
            Long userId,
            String userRole
    );

    List<Conversation> findAllByUserIdAndUserRoleOrderByUpdatedAtDesc(
            Long userId,
            String userRole
    );
}