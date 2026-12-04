package com.devtunde.posbackend.order.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.UUID;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SessionResponse(
        UUID publicId,
        String status,
        UUID operatorPublicId,
        UUID storePublicId,
        LocalDateTime openedAt,
        LocalDateTime closedAt,
        String tillNumber) {
}
