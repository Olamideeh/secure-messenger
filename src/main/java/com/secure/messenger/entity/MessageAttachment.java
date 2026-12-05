
package com.secure.messenger.entity;

import com.secure.messenger.enums.AttachmentUploadStatus;
import com.secure.messenger.enums.StorageDeleteStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "message_attachments",
        indexes = {
                @Index(
                        name = "idx_attachments_message",
                        columnList = "message_id"
                ),
                @Index(
                        name = "idx_attachments_pending_deletion",
                        columnList = "storage_delete_status, next_storage_delete_attempt_at"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class MessageAttachment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private Message message;

    @Column(name = "storage_key", nullable = false, unique = true)
    private String storageKey;

    @Column(name = "storage_upload_id")
    private String storageUploadId;

    @Column(name = "encrypted_size_bytes", nullable = false)
    private Long encryptedSizeBytes;

    @Column(name = "ciphertext_hash", nullable = false, length = 32)
    private byte[] ciphertextHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "upload_status", nullable = false, length = 20)
    private AttachmentUploadStatus uploadStatus =
            AttachmentUploadStatus.PENDING;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_delete_status", nullable = false, length = 20)
    private StorageDeleteStatus storageDeleteStatus =
            StorageDeleteStatus.NOT_REQUESTED;

    @Column(name = "storage_delete_requested_at")
    private OffsetDateTime storageDeleteRequestedAt;

    @Column(name = "storage_deleted_at")
    private OffsetDateTime storageDeletedAt;

    @Column(name = "storage_delete_attempt_count", nullable = false)
    private Integer storageDeleteAttemptCount = 0;

    @Column(name = "next_storage_delete_attempt_at")
    private OffsetDateTime nextStorageDeleteAttemptAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }

        if (uploadStatus == null) {
            uploadStatus = AttachmentUploadStatus.PENDING;
        }

        if (storageDeleteStatus == null) {
            storageDeleteStatus = StorageDeleteStatus.NOT_REQUESTED;
        }

        if (storageDeleteAttemptCount == null) {
            storageDeleteAttemptCount = 0;
        }
    }
}
