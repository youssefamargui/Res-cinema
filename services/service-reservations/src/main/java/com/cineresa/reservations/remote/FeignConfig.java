package com.cineresa.reservations.remote;

import org.springframework.context.annotation.Bean;

import feign.codec.ErrorDecoder;

/**
 * Configuration appliquee explicitement a chaque client Feign
 * (via @FeignClient(configuration = FeignConfig.class)) : decoding homogene des erreurs.
 */
public class FeignConfig {

    @Bean
    public ErrorDecoder remoteErrorDecoder() {
        return new RemoteErrorDecoder();
    }
}
