package com.propertymanagement.server.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Loads a plain {@code .env} file from the working directory into the Spring
 * {@link org.springframework.core.env.Environment} so local secrets — database
 * credentials, the JWT signing secret, Google OAuth client credentials — can
 * live in one gitignored file instead of being exported by hand or pasted
 * into IDE run configurations.
 *
 * <p>Supported syntax (deliberately minimal): {@code KEY=value} lines; blank
 * lines and {@code #} comment lines are ignored; an optional {@code export }
 * prefix is accepted; values may be wrapped in matching single or double
 * quotes, which are stripped. Inline comments are NOT stripped — everything
 * after the first {@code =} belongs to the value.
 *
 * <p>The file is optional: when it is missing or unreadable this is a no-op
 * and startup is never affected. Values are registered as the LAST property
 * source, so anything set more explicitly still wins: OS environment
 * variables, command-line arguments and profile YAML all outrank
 * {@code .env}. The {@code ${VAR:default}} placeholders in application.yml
 * therefore resolve from this file whenever the variable is not set more
 * explicitly.
 *
 * <p>Registered through the {@code org.springframework.boot.EnvironmentPostProcessor}
 * key of {@code META-INF/spring.factories} — Boot 4's registration point for
 * post-processors (the older {@code ...EnvironmentPostProcessor.imports} file
 * is consulted by no Boot version). It runs after config-data processing, so
 * config files are already in place when the dotenv source is appended at
 * the bottom.
 */
public class DotenvEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final String SOURCE_NAME = "dotenv";
    private static final String DOTENV_FILE = ".env";
    private static final String EXPORT_PREFIX = "export ";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        postProcessEnvironment(environment, Path.of(DOTENV_FILE));
    }

    /** Test seam: identical logic, but with the .env path injected. */
    void postProcessEnvironment(ConfigurableEnvironment environment, Path dotenv) {
        if (environment.getPropertySources().contains(SOURCE_NAME)) {
            return;
        }
        if (!Files.isRegularFile(dotenv)) {
            return;
        }
        Map<String, Object> values = new HashMap<>();
        try {
            for (String line : Files.readAllLines(dotenv, StandardCharsets.UTF_8)) {
                String entry = line.strip();
                if (entry.isEmpty() || entry.startsWith("#")) {
                    continue;
                }
                if (entry.startsWith(EXPORT_PREFIX)) {
                    entry = entry.substring(EXPORT_PREFIX.length()).strip();
                }
                int separator = entry.indexOf('=');
                if (separator <= 0) {
                    continue;
                }
                String key = entry.substring(0, separator).strip();
                String value = stripQuotes(entry.substring(separator + 1).strip());
                if (!key.isEmpty()) {
                    values.put(key, value);
                }
            }
        } catch (IOException | RuntimeException e) {
            // Unreadable or malformed .env: ignore it rather than failing startup.
            return;
        }
        if (!values.isEmpty()) {
            environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, values));
        }
    }

    private static String stripQuotes(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '\'' || first == '"') && first == last) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
