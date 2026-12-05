package com.jasaks.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Tests that every API request is logged with its client instance ID.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ClientRequestLoggingFilterTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void logsTheClientIdWithEachRequest(final CapturedOutput output)
            throws Exception {
        mockMvc.perform(get("/api/spaces").header("X-Client-ID", "abc-123"))
                .andExpect(status().isOk());

        assertThat(output).contains("client=abc-123 GET /api/spaces -> 200");
    }

    @Test
    void logsNoneWhenTheHeaderIsMissing(final CapturedOutput output)
            throws Exception {
        mockMvc.perform(get("/api/spaces")).andExpect(status().isOk());

        assertThat(output).contains("client=none GET /api/spaces -> 200");
    }

    @Test
    void stripsLineBreaksFromTheClientId(final CapturedOutput output)
            throws Exception {
        mockMvc.perform(get("/api/spaces")
                        .header("X-Client-ID", "evil\nFAKE LOG LINE"))
                .andExpect(status().isOk());

        assertThat(output).contains("client=evil_FAKE LOG LINE GET");
    }
}
