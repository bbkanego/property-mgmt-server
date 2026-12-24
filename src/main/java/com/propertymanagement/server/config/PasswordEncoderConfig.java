package com.propertymanagement.server.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing configuration.
 *
 * Only the lightweight spring-security-crypto library is used — BCrypt hashes
 * for the users table. Bearer-token handling lives in the security package
 * (a custom JWT filter); if the project later adopts the full Spring Security
 * stack, this encoder bean carries over unchanged.
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
