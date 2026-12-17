package com.snap2insight.storevisit.controller;

import com.snap2insight.storevisit.service.VisitService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = VisitController.class)
@TestPropertySource(properties = "app.auth.api-key=test-secret-key")
class VisitControllerValidationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VisitService visitService;

    @Test
    void rejectsRequestWithWrongApiKey() throws Exception {
        String validJson = """
                {
                  "visitId": "b7e1c0de-1111-4444-8888-1234567890ab",
                  "storeId": "ST-1042",
                  "repId": "REP-77",
                  "capturedAt": "2026-11-10T09:42:00+05:30",
                  "photos": [],
                  "answers": []
                }
                """;

        mockMvc.perform(post("/visits")
                        .header("X-API-Key", "wrong-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validJson))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidVisitPayloadWithFieldErrors() throws Exception {
        String invalidJson = """
                {
                  "visitId": "b7e1c0de-1111-4444-8888-1234567890ab",
                  "storeId": "",
                  "repId": "REP-77",
                  "capturedAt": "2026-11-10T09:42:00+05:30",
                  "photos": [
                    { "photoId": "p1", "sizeBytes": -10, "sha256": "not-a-valid-sha256" }
                  ],
                  "answers": []
                }
                """;

        mockMvc.perform(post("/visits")
                        .header("X-API-Key", "test-secret-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation Error"))
                .andExpect(jsonPath("$.errors.storeId").exists())
                .andExpect(jsonPath("$.errors['photos[0].sizeBytes']").exists())
                .andExpect(jsonPath("$.errors['photos[0].sha256']").exists());
    }
}
