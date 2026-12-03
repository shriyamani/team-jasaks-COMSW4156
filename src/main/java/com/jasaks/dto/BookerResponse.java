package com.jasaks.dto;

import com.jasaks.model.Booker;

/**
 * Response body returned after registering or looking up a booker.
 *
 * @param bookerId unique identifier of the booker
 * @param name display name of the booker
 */
public record BookerResponse(
        String bookerId,
        String name
) {
    /**
     * Converts a saved Booker entity into an API response object.
     *
     * @param booker the saved booker entity from the database
     * @return the response object sent back as JSON
     */
    public static BookerResponse from(final Booker booker) {
        return new BookerResponse(
                booker.getBookerId(),
                booker.getName()
        );
    }
}
