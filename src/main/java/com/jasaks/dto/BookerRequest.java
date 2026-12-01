package com.jasaks.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body sent by a client to register a new booker.
 *
 * @param bookerId unique identifier chosen for the booker
 * @param name display name of the booker
 */
public record BookerRequest(
        @NotBlank(message = "bookerId is required")
        String bookerId,

        @NotBlank(message = "name is required")
        String name
) {
}
