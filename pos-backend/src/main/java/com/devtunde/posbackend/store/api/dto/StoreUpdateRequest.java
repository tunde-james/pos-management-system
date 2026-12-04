package com.devtunde.posbackend.store.api.dto;

import com.devtunde.posbackend.common.api.validation.ValidPhoneNumber;
import com.devtunde.posbackend.store.api.StoreStatus;
import com.devtunde.posbackend.store.api.StoreType;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

public record StoreUpdateRequest(
        @Pattern(regexp = "(?U)(?s).*\\S.*", message = "Brand must not be blank")
        @Size(max = 100, message = "Brand must be at most 100 characters")
        String brand,

        @Size(max = 500, message = "Description must be at most 500 characters")
        String description,

        StoreType storeType,

        StoreStatus status,

        UUID storeAdminPublicId,

        @Valid Contact contact,

        @Size(max = 32) String rcNumber,

        @Size(max = 64) String tin,

        @JsonFormat(pattern = "HH:mm[:ss]") LocalTime openTime,

        @JsonFormat(pattern = "HH:mm[:ss]") LocalTime closeTime,

        List<DayOfWeek> workingDays) {

    public record Contact(
            @NotBlank(message = "Address is required")
            @Size(max = 255, message = "Address must be at most 255 characters")
            String address,

            @NotBlank(message = "Phone is required") @ValidPhoneNumber
            String phone,

            @NotBlank(message = "Contact email is required")
            @Size(max = 254, message = "Contact email must be at most 254 characters")
            @Email(
                    regexp = "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
                    message = "Please provide a valid contact email address")
            String email) {
    }
}
