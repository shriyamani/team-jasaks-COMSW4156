package com.jasaks.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body sent by a client to register a new booker.
 *
 * @param bookerId unique identifier chosen for the booker
 * @param name display name of the person booking spaces
 */
public record BookerRequest(
        @NotBlank(message = "bookerId is required")
        @Size(max = 64, message = "bookerId must be at most 64 characters")
        @Pattern(regexp = "[A-Za-z0-9._-]+",
                message = "bookerId may only contain letters, numbers, "
                        + "dots, underscores, and hyphens")
        String bookerId,

        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must be at most 100 characters")
        String name
) {
}
