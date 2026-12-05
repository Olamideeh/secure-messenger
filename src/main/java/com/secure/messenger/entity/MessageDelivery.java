
package com.secure.messenger.entity;

import com.secure.messenger.enums.DeliveryPurpose;
import com.secure.messenger.enums.DeliveryStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "message_deliveries",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_message_device_version",
                        columnNames = {
                                "message_id",
                                "recipient_device_id",
                                "message_version",
                                "delivery_purpose"
                        }
                )
        },
        indexes = {
                @Index(
                        name = "idx_deliveries_device_status",
                        columnList = "recipient_device_id, status, next_attempt_at, created_at"
                ),
                @Index(
                        name = "idx_deliveries_message_version",
                        columnList = "message_id, message_version"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class MessageDelivery {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    private Message message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_device_id", nullable = false)
    private Device recipientDevice;

    @Column(name = "message_version", nullable = false)
    private Integer messageVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_purpose", nullable = false, length = 20)
    private DeliveryPurpose deliveryPurpose;

    @Column(name = "ciphertext", nullable = false)
    private byte[] ciphertext;

    @Column(name = "encryption_protocol", nullable = false, length = 50)
    private String encryptionProtocol;

    @Column(name = "protocol_version", nullable = false, length = 50)
    private String protocolVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DeliveryStatus status = DeliveryStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private Integer attemptCount = 0;

    @Column(name = "next_attempt_at")
    private OffsetDateTime nextAttemptAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "delivered_at")
    private OffsetDateTime deliveredAt;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }

        if (status == null) {
            status = DeliveryStatus.PENDING;
        }

        if (attemptCount == null) {
            attemptCount = 0;
        }
    }
}
