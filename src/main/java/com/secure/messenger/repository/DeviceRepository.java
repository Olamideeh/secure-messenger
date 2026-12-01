package com.secure.messenger.repository;

import com.secure.messenger.entity.Device;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DeviceRepository extends JpaRepository<Device, UUID> {
    Optional<Device> findAllByUser_Id(UUID userId);
}
