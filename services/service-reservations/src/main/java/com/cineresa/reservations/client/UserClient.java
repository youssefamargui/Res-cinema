package com.cineresa.reservations.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.cineresa.reservations.client.dto.UserDto;
import com.cineresa.reservations.remote.FeignConfig;

/**
 * Validation du spectateur aupres de service-utilisateurs (V4), via Eureka + load balancing.
 */
@FeignClient(name = "service-utilisateurs", configuration = FeignConfig.class)
public interface UserClient {

    @GetMapping("/users/{id}")
    UserDto findById(@PathVariable("id") Long id);
}
