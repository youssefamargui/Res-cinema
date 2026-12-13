package com.cineresa.payments.remote;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import feign.Response;
import feign.Util;
import feign.codec.ErrorDecoder;

public class RemoteErrorDecoder implements ErrorDecoder {

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public Exception decode(String methodKey, Response response) {
        int status = response.status();
        String code = status >= 500 ? "DEPENDENCY_UNAVAILABLE" : "REMOTE_ERROR";
        String message = "erreur du service distant (" + status + ")";
        try {
            if (response.body() != null) {
                String body = Util.toString(response.body().asReader(StandardCharsets.UTF_8));
                JsonNode json = mapper.readTree(body);
                if (json.hasNonNull("code")) {
                    code = json.get("code").asText();
                }
                if (json.hasNonNull("message")) {
                    message = json.get("message").asText();
                }
            }
        } catch (Exception ignored) {
            // corps illisible
        }
        return new RemoteServiceException(status, code, message);
    }
}
