package com.secure.messenger.dto;

import com.secure.messenger.enums.DevicePlatform;
import com.secure.messenger.enums.DeviceStatus;
import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;
@Getter
@Setter
public class DeviceResponse {

    private UUID id;
    private String deviceName;
    private DevicePlatform platform;
    private DeviceStatus status;
    private OffsetDateTime createdAt;
    private OffsetDateTime approvedAt;

    public DeviceResponse(
            UUID id,
            String deviceName,
            DevicePlatform platform,
            DeviceStatus status,
            OffsetDateTime createdAt,
            OffsetDateTime approvedAt
    ) {
        this.id = id;
        this.deviceName = deviceName;
        this.platform = platform;
        this.status = status;
        this.createdAt = createdAt;
        this.approvedAt = approvedAt;
    }

}