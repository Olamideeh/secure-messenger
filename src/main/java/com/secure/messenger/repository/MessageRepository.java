
package com.secure.messenger.repository;

import com.secure.messenger.entity.Message;
import com.secure.messenger.enums.DeliveryPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    Optional<Message> findBySenderDevice_IdAndIdempotencyKey(
            UUID senderDeviceId,
            UUID idempotencyKey
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Message m WHERE m.id = :messageId")
    Optional<Message> findByIdForUpdate(
            @Param("messageId") UUID messageId
    );

    @EntityGraph(attributePaths = {
            "senderDevice",
            "senderDevice.user"
    })
    @Query("""
        SELECT m
        FROM Message m
        WHERE m.conversation.id = :conversationId
          AND m.deletedForEveryoneAt IS NULL

          AND NOT EXISTS (
              SELECT mud.id
              FROM MessageUserDeletion mud
              WHERE mud.message.id = m.id
                AND mud.user.id = :userId
          )

          AND EXISTS (
              SELECT d.id
              FROM MessageDelivery d
              WHERE d.message.id = m.id
                AND d.recipientDevice.id = :deviceId
                AND d.messageVersion = m.editVersion
                AND d.deliveryPurpose IN :purposes
          )

          AND (
              :beforeCreatedAt IS NULL
              OR m.createdAt < :beforeCreatedAt
              OR (
                  m.createdAt = :beforeCreatedAt
                  AND m.id < :beforeId
              )
          )

        ORDER BY m.createdAt DESC, m.id DESC
        """)
    List<Message> findHistoryPage(
            @Param("conversationId") UUID conversationId,
            @Param("userId") UUID userId,
            @Param("deviceId") UUID deviceId,
            @Param("purposes") Collection<DeliveryPurpose> purposes,
            @Param("beforeCreatedAt") OffsetDateTime beforeCreatedAt,
            @Param("beforeId") UUID beforeId,
            Pageable pageable
    );
}
