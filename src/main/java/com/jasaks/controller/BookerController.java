package com.jasaks.controller;

import com.jasaks.dto.BookerRequest;
import com.jasaks.dto.BookerResponse;
import com.jasaks.service.BookerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing endpoints for booker registration and lookup.
 */
@RestController
@Validated
@RequestMapping("/api/bookers")
public class BookerController {

    /** Service that handles booker registration and lookup rules. */
    private final BookerService bookerService;

    /**
     * Creates a BookerController with the required service.
     *
     * @param bookerService service that handles booker operations
     */
    public BookerController(final BookerService bookerService) {
        this.bookerService = bookerService;
    }

    /**
     * Looks up a registered booker by ID.
     * Returns 200 OK if found or 404 Not Found if not registered.
     *
     * @param bookerId identifier of the booker to look up
     * @return the matching booker details
     */
    @GetMapping("/{bookerId}")
    public BookerResponse getBooker(@PathVariable final String bookerId) {
        return bookerService.getBooker(bookerId);
    }

    /**
     * Registers a new booker so they can create reservations.
     * Returns 201 Created on success or 409 Conflict if bookerId exists.
     *
     * @param request JSON body containing bookerId and name
     * @return the newly registered booker
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookerResponse registerBooker(
            @Valid @RequestBody final BookerRequest request) {
        return bookerService.registerBooker(request);
    }
}
