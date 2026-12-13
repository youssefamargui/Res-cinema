package com.cineresa.users;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Tests d'intégration du jalon V1 (service-utilisateurs) : CRUD, unicité de l'email,
 * validation et endpoint interne /validate utilisé par service-reservations en V4.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UsersApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void creationPuisLectureDunSpectateur() throws Exception {
        long id = createUser("Amal Benali", "amal@example.com");

        mockMvc.perform(get("/users/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("amal@example.com"))
                .andExpect(jsonPath("$.role").value("SPECTATEUR"))
                .andExpect(jsonPath("$.actif").value(true));
    }

    @Test
    void emailEnDoublonRefuseEn409() throws Exception {
        createUser("Premier", "doublon@example.com");

        Map<String, Object> second = new HashMap<>();
        second.put("nom", "Second");
        second.put("email", "doublon@example.com");
        second.put("role", "SPECTATEUR");

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(second)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_USED"));
    }

    @Test
    void emailInvalideRenvoie400() throws Exception {
        Map<String, Object> invalid = new HashMap<>();
        invalid.put("nom", "Sans email");
        invalid.put("email", "pas-un-email");
        invalid.put("role", "SPECTATEUR");

        mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", containsString("email")));
    }

    @Test
    void utilisateurDesactiveEstRefuseParValidate() throws Exception {
        long id = createUser("Inactif", "inactif@example.com");

        mockMvc.perform(get("/users/{id}/validate", id))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/users/{id}/deactivate", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false));

        mockMvc.perform(get("/users/{id}/validate", id))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("USER_INACTIVE"));
    }

    @Test
    void utilisateurInexistantRenvoie404() throws Exception {
        mockMvc.perform(get("/users/{id}", 4242))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    private long createUser(String nom, String email) throws Exception {
        Map<String, Object> user = new HashMap<>();
        user.put("nom", nom);
        user.put("email", email);
        user.put("role", "SPECTATEUR");

        MvcResult result = mockMvc.perform(post("/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(user)))
                .andExpect(status().isCreated())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
}
