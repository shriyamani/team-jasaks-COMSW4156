package com.jasaks.service;

import com.jasaks.dto.BookerRequest;
import com.jasaks.dto.BookerResponse;
import com.jasaks.model.Booker;
import com.jasaks.repository.BookerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Logic for registering and managing bookers.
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
        final Booker saved = bookerRepository.save(
                new Booker(request.bookerId(), request.name()));
        return BookerResponse.from(saved);
    }
}
