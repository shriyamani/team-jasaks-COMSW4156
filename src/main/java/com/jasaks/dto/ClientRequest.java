package com.jasaks.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Request body sent once by a client application to register itself.
 *
 * @param name display name of the client application
 */
public record ClientRequest(
        @NotBlank(message = "name is required")
        String name
) {
}
