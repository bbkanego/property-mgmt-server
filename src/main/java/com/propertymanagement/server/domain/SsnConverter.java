package com.propertymanagement.server.domain;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Encrypts the applicant SSN at rest (AES-256-GCM): the applications.ssn
 * column holds base64(12-byte IV || ciphertext || 16-byte auth tag) —
 * never plaintext. A fresh random IV per encryption means the same SSN
 * stored on two applications is not comparable, let alone readable.
 *
 * Hibernate instantiates converters itself — they are not Spring beans —
 * so the encryption key travels through a static holder:
 * {@code SsnEncryptionConfig} (config package) calls
 * {@link #configureSecret(String)} at startup with app.ssn.secret.
 * Contexts without that wiring (e.g. @DataJpaTest slices, which skip
 * component scanning) fall back to a documented development key — fine
 * for tests, never for production. The "release" profile has no fallback
 * for the secret itself, so a deployed server always configures a real key.
 *
 * The key is SHA-256 of the configured secret, so an any-length secret
 * yields the required 256-bit AES key (same derivation idea as the JWT
 * secret, which jjwt requires to be ≥32 bytes outright).
 */
@Converter
public class SsnConverter implements AttributeConverter<String, String> {

    /** GCM standard: 96-bit IV, 128-bit authentication tag. */
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;

    /** Development fallback; replaced at startup by SsnEncryptionConfig. */
    private static final String DEV_SECRET = "dev-only-ssn-secret-do-not-use-in-production";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static volatile SecretKey key = deriveKey(DEV_SECRET);

    /** Point the converter at the real key (called once, at startup). */
    public static void configureSecret(String secret) {
        if (secret != null && !secret.isBlank()) {
            key = deriveKey(secret);
        }
    }

    @Override
    public String convertToDatabaseColumn(String ssn) {
        if (ssn == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] ciphertext = cipher.doFinal(ssn.getBytes(StandardCharsets.UTF_8));
            byte[] envelope = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, envelope, 0, iv.length);
            System.arraycopy(ciphertext, 0, envelope, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(envelope);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to encrypt SSN for storage", e);
        }
    }

    @Override
    public String convertToEntityAttribute(String stored) {
        if (stored == null) {
            return null;
        }
        try {
            byte[] envelope = Base64.getDecoder().decode(stored);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key,
                    new GCMParameterSpec(TAG_LENGTH_BITS, envelope, 0, IV_LENGTH_BYTES));
            byte[] plaintext = cipher.doFinal(
                    envelope, IV_LENGTH_BYTES, envelope.length - IV_LENGTH_BYTES);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            // Fail loudly: a wrong app.ssn.secret or corrupted row must not
            // masquerade as "no SSN on file".
            throw new IllegalStateException(
                    "Stored SSN could not be decrypted — wrong app.ssn.secret or corrupted data", e);
        }
    }

    private static SecretKey deriveKey(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(digest, "AES");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable on this JVM", e);
        }
    }
}