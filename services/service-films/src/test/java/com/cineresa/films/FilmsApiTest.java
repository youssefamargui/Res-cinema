package com.cineresa.films;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Tests d'intégration du jalon V1 (service-films) : CRUD, validation, erreurs normalisées
 * et stock de places atomique (V4) sur une base H2 en mémoire.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FilmsApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void crudFilmComplet() throws Exception {
        long movieId = createMovie("Dune : Deuxième Partie");

        mockMvc.perform(get("/movies/{id}", movieId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value("Dune : Deuxième Partie"));

        mockMvc.perform(get("/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").exists());
    }

    @Test
    void filmInexistantRenvoie404AvecCodeMetier() throws Exception {
        mockMvc.perform(get("/movies/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MOVIE_NOT_FOUND"))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void corpsInvalideRenvoie400() throws Exception {
        Map<String, Object> invalid = new HashMap<>();
        invalid.put("titre", "");
        invalid.put("dureeMinutes", 0);
        invalid.put("genre", "");
        invalid.put("ageMinimum", -3);

        mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message", containsString("titre")));
    }

    @Test
    void filmReferenceParUneSeanceNePeutPasEtreSupprime() throws Exception {
        long movieId = createMovie("Film référencé");
        createProjection(movieId, 80, BigDecimal.valueOf(11.50));

        mockMvc.perform(delete("/movies/{id}", movieId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESOURCE_IN_USE"));
    }

    @Test
    void reservationDePlacesAtomiqueEtLiberationIdempotente() throws Exception {
        long movieId = createMovie("Film stock");
        long projectionId = createProjection(movieId, 120, BigDecimal.valueOf(9.90));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":2,\"reference\":\"CR-TEST-0001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(118));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":2,\"reference\":\"CR-TEST-0001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(118));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":500,\"reference\":\"CR-TEST-0002\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEATS_UNAVAILABLE"))
                .andExpect(jsonPath("$.message", containsString("disponible 118")));

        // Compensation : une seule libération pour une même opération.
        mockMvc.perform(post("/projections/{id}/seats/release", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":2,\"reference\":\"CR-TEST-0001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(120));

        mockMvc.perform(post("/projections/{id}/seats/release", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":2,\"reference\":\"CR-TEST-0001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(120));
    }

    @Test
    void operationDeStockRejoueeAvecUnCorpsDifferentEstRefusee() throws Exception {
        long movieId = createMovie("Film opération idempotente");
        long projectionId = createProjection(movieId, 20, BigDecimal.valueOf(8.00));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":2,\"reference\":\"CR-TEST-0003\",\"operationId\":\"op-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.placesRestantes").value(18));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":3,\"reference\":\"CR-TEST-0003\",\"operationId\":\"op-1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void seanceAnnuleeRefuseLesReservations() throws Exception {
        long movieId = createMovie("Film annulé");
        long projectionId = createProjection(movieId, 50, BigDecimal.valueOf(8.00));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/projections/{id}/cancel", projectionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("ANNULEE"));

        mockMvc.perform(post("/projections/{id}/seats/reserve", projectionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombrePlaces\":1,\"reference\":\"cancel-test\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCREENING_CANCELLED"));
    }

    private long createMovie(String titre) throws Exception {
        Map<String, Object> movie = new HashMap<>();
        movie.put("titre", titre);
        movie.put("dureeMinutes", 120);
        movie.put("genre", "Drame");
        movie.put("ageMinimum", 10);
        movie.put("synopsis", "Synopsis de test.");

        MvcResult result = mockMvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(movie)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asLong();
    }

    private long createProjection(long movieId, int places, BigDecimal tarif) throws Exception {
        Map<String, Object> projection = new HashMap<>();
        projection.put("filmId", movieId);
        projection.put("nomSalle", "Salle 1");
        projection.put("dateHeure", LocalDateTime.now().plusDays(3).withNano(0).toString());
        projection.put("tarifUnitaire", tarif);
        projection.put("placesTotales", places);

        MvcResult result = mockMvc.perform(post("/projections")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(projection)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("id").asLong();
    }
}
