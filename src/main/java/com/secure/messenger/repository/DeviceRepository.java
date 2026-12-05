
package com.secure.messenger.repository;

import com.secure.messenger.entity.Device;
import com.secure.messenger.enums.DeviceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {

    List<Device> findAllByUser_Id(UUID userId);

    Optional<Device> findByIdAndUser_IdAndStatus(
            UUID deviceId,
            UUID userId,
            DeviceStatus status
    );

    List<Device> findAllByUser_IdAndStatus(
            UUID userId,
            DeviceStatus status
    );

}
