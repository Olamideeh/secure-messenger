
package com.secure.messenger.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "message_user_deletions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_message_user_deletion",
                        columnNames = {"message_id", "user_id"}
                )
        },
        indexes = {
                @Index(
                        name = "idx_user_deletions_user",
                        columnList = "user_id, deleted_at"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class MessageUserDeletion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private Message message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "deleted_at", nullable = false, updatable = false)
    private OffsetDateTime deletedAt;

    @PrePersist
    protected void onCreate() {
        if (deletedAt == null) {
            deletedAt = OffsetDateTime.now();
        }
    }
}
