package com.cineresa.payments.remote;

import org.springframework.context.annotation.Bean;
import org.slf4j.MDC;

import feign.RequestInterceptor;
import feign.codec.ErrorDecoder;

public class FeignConfig {

    @Bean
    public ErrorDecoder remoteErrorDecoder() {
        return new RemoteErrorDecoder();
    }

    @Bean
    public RequestInterceptor correlationIdInterceptor() {
        return template -> {
            String correlationId = MDC.get("correlationId");
            if (correlationId != null) {
                template.header(CorrelationIdFilter.HEADER, correlationId);
            }
        };
    }
}
