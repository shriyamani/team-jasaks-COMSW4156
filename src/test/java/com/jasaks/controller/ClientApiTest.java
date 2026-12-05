package com.jasaks.controller;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jasaks.model.Client;
import com.jasaks.repository.ClientRepository;
import com.jasaks.support.ApiTestBase;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * API tests for POST /api/clients
 *
 * name: required, 1 to 100 characters. The server makes up the
 * clientId (a random UUID) and the createdAt time; the client can't choose
 * either. Every test runs in a transaction that is rolled back.
 */
class ClientApiTest extends ApiTestBase {

    /** Lower-case UUID, as UUID.toString() writes it. */
    private static final String UUID_PATTERN =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Autowired
    private ClientRepository clients;

    private ResultActions register(final String json) throws Exception {
        return postJson("/api/clients", json);
    }

    private ResultActions registerNamed(final String name) throws Exception {
        return register("""
                {"name": "%s"}
                """.formatted(name));
    }

    /** Valid partition for request body's clientID, name, and created at are saved. */
    @Test
    void registersAClientWithAGeneratedIdAndTime() throws Exception {
        Instant before = Instant.now();

        ResultActions result = registerNamed("Mobile App")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clientId", matchesPattern(UUID_PATTERN)))
                .andExpect(jsonPath("$.name").value("Mobile App"))
                .andExpect(jsonPath("$.createdAt", notNullValue()));

        String id = clientIdFrom(result);
        Client saved = clients.findById(id).orElseThrow();
        assertEquals("Mobile App", saved.getName());
        // createdAt is set by the server at registration time.
        assertFalse(saved.getCreatedAt().isBefore(before));
    }

    /** Valid partition for client with same name getting different ids for different instances. */
    @Test
    void twoClientsWithTheSameNameGetDifferentIds() throws Exception {
        String first = clientIdFrom(registerNamed("Web App")
                .andExpect(status().isCreated()));
        String second = clientIdFrom(registerNamed("Web App")
                .andExpect(status().isCreated()));

        assertNotEquals(first, second);
        assertEquals(2, clients.findAll().stream()
                .filter(c -> c.getName().equals("Web App")).count());
    }

    /** Valid partition for request body that tries to include its own given clientId. */
    @Test
    void aClientIdInTheBodyIsIgnored() throws Exception {
        String id = clientIdFrom(register("""
                {"clientId": "my-own-id", "name": "Web App"}
                """).andExpect(status().isCreated()));

        assertNotEquals("my-own-id", id);
        assertFalse(clients.existsById("my-own-id"));
    }

    /** Valid boundary partition for length of name between 1-100 characters. */
    @Test
    void acceptsANameOfOneAndOfExactly100Characters() throws Exception {
        registerNamed("A").andExpect(status().isCreated());
        registerNamed("n".repeat(100)).andExpect(status().isCreated());
    }

    /** Invalid boundary partition length of name longer than 100 characters. */
    @Test
    void rejectsANameOf101Characters() throws Exception {
        registerNamed("n".repeat(101)).andExpect(status().isBadRequest());
    }

    /** Invalid partition for client name is empty string or only spaces. */
    @ParameterizedTest(name = "name \"{0}\"")
    @ValueSource(strings = {"", "   "})
    void rejectsABlankName(final String name) throws Exception {
        registerNamed(name).andExpect(status().isBadRequest());
    }

    /** Invalid partition for client name that is missing/not given in request. */
    @Test
    void rejectsAMissingName() throws Exception {
        register("{}").andExpect(status().isBadRequest());
    }

    /** Invalid partition of request body that is invalid and must be rejected. */
    @Test
    void aRejectedRegistrationSavesNothing() throws Exception {
        long before = clients.count();

        registerNamed("").andExpect(status().isBadRequest());

        assertEquals(before, clients.count());
    }

    /** Invalid partition for request body containing malformed JSON. */
    @Test
    void rejectsMalformedJson() throws Exception {
        register("{not json").andExpect(status().isBadRequest());
    }

    /** Invalid partition for request body whose content type is not JSON format. */
    @Test
    void rejectsABodyThatIsNotJson() throws Exception {
        mvc.perform(post("/api/clients")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("Mobile App"))
                .andExpect(status().isUnsupportedMediaType());
    }

    /** Invalid partition for API Get method that is not allowed for clients. */
    @Test
    void clientsCannotBeListed() throws Exception {
        mvc.perform(get("/api/clients"))
                .andExpect(status().isMethodNotAllowed());
    }

    private static String clientIdFrom(final ResultActions result)
            throws Exception {
        return JsonPath.read(
                result.andReturn().getResponse().getContentAsString(),
                "$.clientId");
    }
}
