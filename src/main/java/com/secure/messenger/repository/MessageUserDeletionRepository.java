
package com.secure.messenger.repository;

import com.secure.messenger.entity.MessageUserDeletion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MessageUserDeletionRepository
        extends JpaRepository<MessageUserDeletion, UUID> {

    Optional<MessageUserDeletion> findByMessage_IdAndUser_Id(
            UUID messageId,
            UUID userId
    );
}
