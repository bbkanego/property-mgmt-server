package com.propertymanagement.server.support;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * Small utility for generating BCrypt hashes to seed into users.password_hash
 * (see db/data.sql).
 *
 * Usage:
 *   ./mvnw -q compile org.codehaus.mojo:exec-maven-plugin:3.5.0:java \
 *       -Dexec.mainClass=com.propertymanagement.server.support.PasswordHashGenerator \
 *       -Dexec.args="admin-password another-password"
 *
 * Each argument is hashed independently (BCrypt salts per hash); paste the
 * printed hashes into db/data.sql.
 */
public final class PasswordHashGenerator {

    private PasswordHashGenerator() {
    }

    public static void main(String[] args) {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        if (args.length == 0) {
            System.out.println("Usage: PasswordHashGenerator <password> [<password> ...]");
            return;
        }
        for (String password : args) {
            System.out.println(encoder.encode(password));
        }
    }
}
