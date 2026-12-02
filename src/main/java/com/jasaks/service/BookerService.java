package com.jasaks.service;

import com.jasaks.dto.BookerRequest;
import com.jasaks.dto.BookerResponse;
import com.jasaks.model.Booker;
import com.jasaks.repository.BookerRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Business logic for registering and managing bookers.
 */
@Service
public class BookerService {

    /** Database repository used to check and save bookers. */
    private final BookerRepository bookerRepository;

    /**
     * Creates a BookerService with the required repository.
     *
     * @param bookerRepository repository for booker persistence
     */
    public BookerService(final BookerRepository bookerRepository) {
        this.bookerRepository = bookerRepository;
    }

    /**
     * Looks up a registered booker by ID.
     * Throws 404 Not Found if no booker exists with that ID.
     *
     * @param bookerId the booker identifier to look up
     * @return the matching booker details
     */
    @Transactional(readOnly = true)
    public BookerResponse getBooker(final String bookerId) {
        final Booker booker = bookerRepository.findById(bookerId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Booker not found: " + bookerId));
        return BookerResponse.from(booker);
    }

    /**
     * Saves a new booker if the requested bookerId is not already taken.
     * Throws 409 Conflict if a booker with that ID already exists.
     *
     * @param request the bookerId and name from the API request
     * @return the newly saved booker details
     */
    @Transactional
    public BookerResponse registerBooker(final BookerRequest request) {
        if (bookerRepository.existsById(request.bookerId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booker already exists: " + request.bookerId());
        }
        try {
            final Booker saved = bookerRepository.saveAndFlush(
                    new Booker(request.bookerId(), request.name()));
            return BookerResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booker already exists: " + request.bookerId(),
                    ex);
        }
    }
}
