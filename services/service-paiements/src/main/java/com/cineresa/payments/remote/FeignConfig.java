package com.cineresa.payments.remote;

import org.springframework.context.annotation.Bean;

import feign.codec.ErrorDecoder;

public class FeignConfig {

    @Bean
    public ErrorDecoder remoteErrorDecoder() {
        return new RemoteErrorDecoder();
    }
}
