package com.jasaks.controller;

import com.jasaks.dto.ClientRequest;
import com.jasaks.dto.ClientResponse;
import com.jasaks.service.ClientService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing the client registration endpoint.
 */
@RestController
@Validated
@RequestMapping("/api/clients")
public class ClientController {

    /** Service that handles client registration. */
    private final ClientService clientService;

    /**
     * Creates a ClientController with the required service.
     *
     * @param clientService service that handles client registration
     */
    public ClientController(final ClientService clientService) {
        this.clientService = clientService;
    }

    /**
     * Registers a new client application and returns its generated clientId.
     *
     * @param request JSON body containing the client name
     * @return the registered client with its generated clientId
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClientResponse registerClient(
            @Valid @RequestBody final ClientRequest request) {
        return clientService.registerClient(request);
    }
}
