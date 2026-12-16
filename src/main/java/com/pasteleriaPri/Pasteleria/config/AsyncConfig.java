package com.pasteleriaPri.Pasteleria.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/** Turns on @Async; the executor is the one Spring Boot auto-configures. */
@Configuration
@EnableAsync
public class AsyncConfig {
}
