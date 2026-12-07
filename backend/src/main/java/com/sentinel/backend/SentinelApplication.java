package com.sentinel.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

/** Sentinel: crime hotspot intelligence. REST API for the Android app. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class SentinelApplication {
    public static void main(String[] args) {
        SpringApplication.run(SentinelApplication.class, args);
    }
}
