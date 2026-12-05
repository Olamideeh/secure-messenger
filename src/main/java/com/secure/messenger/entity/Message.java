
package com.secure.messenger.entity;

import com.secure.messenger.enums.MessageType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

@Entity
@Table(
        name = "messages",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_messages_idempotency",
                        columnNames = {"sender_device_id", "idempotency_key"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_messages_conversation_cursor",
                        columnList = "conversation_id, created_at, id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_device_id", nullable = false)
    private Device senderDevice;

    @Column(name = "idempotency_key", nullable = false)
    private UUID idempotencyKey;

    @Column(name = "request_fingerprint", nullable = false, length = 32)
    private byte[] requestFingerprint;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 20)
    private MessageType messageType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "edited_at")
    private OffsetDateTime editedAt;

    @Column(name = "edit_deadline", nullable = false)
    private OffsetDateTime editDeadline;

    @Column(name = "edit_version", nullable = false)
    private Integer editVersion = 1;

    @Column(name = "deleted_for_everyone_at")
    private OffsetDateTime deletedForEveryoneAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deleted_by_user_id")
    private User deletedByUser;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        }

        if (editDeadline == null) {
            editDeadline = createdAt.plusMinutes(15);
        }

        if (editVersion == null) {
            editVersion = 1;
        }
    }
}
