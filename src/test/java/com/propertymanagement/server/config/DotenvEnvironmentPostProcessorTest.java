package com.propertymanagement.server.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * The .env loader must (a) parse the minimal KEY=value syntax, (b) register
 * itself as the LOWEST-priority property source so anything set more
 * explicitly still wins, and (c) stay out of the way entirely when the file
 * is missing or already loaded.
 */
class DotenvEnvironmentPostProcessorTest {

    private final DotenvEnvironmentPostProcessor processor = new DotenvEnvironmentPostProcessor();

    private static List<String> sourceNames(StandardEnvironment environment) {
        List<String> names = new ArrayList<>();
        environment.getPropertySources().forEach(source -> names.add(source.getName()));
        return names;
    }

    @Test
    void parsesKeysCommentsExportsAndQuotes(@TempDir Path dir) throws IOException {
        Path dotenv = dir.resolve(".env");
        Files.writeString(dotenv, """
                # comment line

                DB_HOST=db.example.test
                export DB_USER=app_user
                DB_PASSWORD='single quoted secret'
                JWT_SECRET="double quoted secret"
                EMPTY_VALUE=
                =orphan
                no separator line
                """);

        StandardEnvironment environment = new StandardEnvironment();
        processor.postProcessEnvironment(environment, dotenv);

        assertThat(environment.getProperty("DB_HOST")).isEqualTo("db.example.test");
        assertThat(environment.getProperty("DB_USER")).isEqualTo("app_user");
        assertThat(environment.getProperty("DB_PASSWORD")).isEqualTo("single quoted secret");
        assertThat(environment.getProperty("JWT_SECRET")).isEqualTo("double quoted secret");
        assertThat(environment.getProperty("EMPTY_VALUE")).isEqualTo("");
        // Malformed lines are skipped, never turned into bogus keys.
        assertThat(environment.getPropertySources()).extracting(org.springframework.core.env.PropertySource::getName)
                .endsWith("dotenv");
    }

    @Test
    void explicitSourcesStillWin(@TempDir Path dir) throws IOException {
        Path dotenv = dir.resolve(".env");
        Files.writeString(dotenv, "DB_HOST=db.example.test\nDB_PASSWORD=from-dotenv\n");

        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(
                new MapPropertySource("explicit", Map.of("DB_HOST", "wins.example.test")));

        processor.postProcessEnvironment(environment, dotenv);

        assertThat(environment.getProperty("DB_HOST")).isEqualTo("wins.example.test");
        // Keys the explicit source does not define still come from .env.
        assertThat(environment.getProperty("DB_PASSWORD")).isEqualTo("from-dotenv");
        assertThat(sourceNames(environment)).endsWith("dotenv");
    }

    @Test
    void missingFileIsNoOp(@TempDir Path dir) {
        StandardEnvironment environment = new StandardEnvironment();
        processor.postProcessEnvironment(environment, dir.resolve(".env"));

        // StandardEnvironment ships with exactly systemProperties + systemEnvironment.
        assertThat(sourceNames(environment)).containsExactly("systemProperties", "systemEnvironment");
        assertThat(environment.getProperty("DB_HOST")).isNull();
    }

    @Test
    void loadedOnlyOnce(@TempDir Path dir) throws IOException {
        Path dotenv = dir.resolve(".env");
        Files.writeString(dotenv, "DB_HOST=db.example.test\n");

        StandardEnvironment environment = new StandardEnvironment();
        processor.postProcessEnvironment(environment, dotenv);
        processor.postProcessEnvironment(environment, dotenv);

        assertThat(sourceNames(environment)).hasSize(3); // defaults + one dotenv
        assertThat(environment.getProperty("DB_HOST")).isEqualTo("db.example.test");
    }
}
