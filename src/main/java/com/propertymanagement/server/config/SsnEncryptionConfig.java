package com.propertymanagement.server.config;

import com.propertymanagement.server.domain.SsnConverter;
import org.springframework.stereotype.Component;

/**
 * Hands the SSN encryption secret to SsnConverter at startup.
 *
 * Hibernate instantiates converters itself — they are not Spring beans —
 * so the key reaches them through SsnConverter's static holder instead of
 * dependency injection. Contexts that skip this component (e.g. @DataJpaTest
 * slices, which do not component-scan) simply leave the converter on its
 * documented development fallback key.
 */
@Component
public class SsnEncryptionConfig {

    public SsnEncryptionConfig(SsnProperties properties) {
        SsnConverter.configureSecret(properties.secret());
    }
}