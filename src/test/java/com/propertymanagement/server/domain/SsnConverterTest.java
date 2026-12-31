package com.propertymanagement.server.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

/**
 * SsnConverter is the at-rest encryption for applications.ssn: the column
 * holds AES-GCM ciphertext (base64), never the SSN itself. These tests pin
 * that contract without Spring — an unconfigured converter falls back to
 * its documented development key, which is exactly what the @DataJpaTest
 * slices see.
 */
class SsnConverterTest {

    private final SsnConverter converter = new SsnConverter();

    @Test
    void roundTripsTheSsn() {
        String stored = converter.convertToDatabaseColumn("123-45-6789");
        assertThat(converter.convertToEntityAttribute(stored)).isEqualTo("123-45-6789");
    }

    @Test
    void storesNoPlaintext() {
        String stored = converter.convertToDatabaseColumn("123456789");
        assertThat(stored).isNotBlank();
        assertThat(stored).doesNotContain("123456789");
    }

    @Test
    void sameSsnEncryptsDifferentlyEveryTime() {
        // A fresh random IV per encryption: two stored rows cannot be
        // compared, let alone matched by eye.
        String first = converter.convertToDatabaseColumn("123456789");
        String second = converter.convertToDatabaseColumn("123456789");
        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void nullStaysNull() {
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToEntityAttribute(null)).isNull();
    }

    @Test
    void tamperedCiphertextFailsLoudly() {
        String stored = converter.convertToDatabaseColumn("123456789");
        byte[] envelope = Base64.getDecoder().decode(stored);
        // Flip a bit in the auth tag so GCM verification no longer matches.
        envelope[envelope.length - 1] ^= 0x01;
        String tampered = Base64.getEncoder().encodeToString(envelope);
        assertThatThrownBy(() -> converter.convertToEntityAttribute(tampered))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("could not be decrypted");
    }

    @Test
    void garbageThatIsNotCiphertextFailsLoudly() {
        assertThatThrownBy(() -> converter.convertToEntityAttribute("not-base64!!"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("could not be decrypted");
    }
}
