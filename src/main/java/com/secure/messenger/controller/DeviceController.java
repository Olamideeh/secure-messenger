package com.secure.messenger.controller;

import com.secure.messenger.dto.DeviceResponse;
import com.secure.messenger.dto.RegisterDeviceRequest;
import com.secure.messenger.entity.Device;
import com.secure.messenger.service.DeviceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/devices")
public class DeviceController {
    private final DeviceService deviceService;
    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @PostMapping("/register")
    public ResponseEntity<DeviceResponse> registerDevice(@Valid @RequestBody RegisterDeviceRequest request) {
        Device device = deviceService.registerDevice(
                request.getDeviceName(),
                request.getPlatform()
        );

        DeviceResponse response = new DeviceResponse(
                device.getId(),
                device.getDeviceName(),
                device.getPlatform(),
                device.getStatus(),
                device.getCreatedAt(),
                device.getApprovedAt()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}