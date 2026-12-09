
package com.secure.messenger.repository;

import com.secure.messenger.entity.MessageDelivery;

import com.secure.messenger.enums.DeliveryPurpose;
import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageDeliveryRepository
        extends JpaRepository<MessageDelivery, UUID> {

    List<MessageDelivery> findAllByRecipientDevice_IdAndStatus(
            UUID deviceId,
            com.secure.messenger.enums.DeliveryStatus status
    );

    List<MessageDelivery> findAllByMessage_IdAndMessageVersion(
            UUID messageId,
            Integer messageVersion
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT d
            FROM MessageDelivery d
            WHERE d.id = :deliveryId
            """)
    Optional<MessageDelivery> findByIdForUpdate(
            @Param("deliveryId") UUID deliveryId
    );

    List<MessageDelivery> findAllByMessage_IdInAndRecipientDevice_IdAndDeliveryPurposeIn(
            Collection<UUID> messageIds,
            UUID deviceId,
            Collection<DeliveryPurpose> purposes
    );

}
