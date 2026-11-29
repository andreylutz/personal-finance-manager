package com.personalfinance.security;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.PasswordHash;
import java.util.Arrays;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

class PasswordHasherTest {
    private final PasswordHasher hasher = new PasswordHasher();

    @Test
    void verifiesCorrectPasswordAndRejectsDifferentPassword() {
        char[] password = "study-password".toCharArray();

        PasswordHash passwordHash = hasher.hash(password);

        assertEquals(600_000, passwordHash.getIterations());
        assertEquals(16, passwordHash.getSalt().length);
        assertEquals(32, passwordHash.getHash().length);
        assertTrue(hasher.verify(password, passwordHash));
        assertFalse(hasher.verify("Study-password".toCharArray(), passwordHash));
    }

    @Test
    void usesDifferentSaltsAndHashesForTheSamePassword() {
        char[] password = "study-password".toCharArray();

        PasswordHash first = hasher.hash(password);
        PasswordHash second = hasher.hash(password);

        assertFalse(Arrays.equals(first.getSalt(), second.getSalt()));
        assertFalse(Arrays.equals(first.getHash(), second.getHash()));
        assertTrue(hasher.verify(password, first));
        assertTrue(hasher.verify(password, second));
    }

    @Test
    void preservesUnicodeAndSurroundingSpacesInPassword() {
        char[] password = "  Учебный🔐пароль  ".toCharArray();

        PasswordHash passwordHash = hasher.hash(password);

        assertTrue(hasher.verify(password, passwordHash));
        assertFalse(hasher.verify("Учебный🔐пароль".toCharArray(), passwordHash));
    }

    @Test
    void doesNotChangePasswordArrayProvidedByCaller() {
        char[] password = "study-password".toCharArray();
        char[] expected = password.clone();

        PasswordHash passwordHash = hasher.hash(password);
        assertArrayEquals(expected, password);

        assertTrue(hasher.verify(password, passwordHash));
        assertArrayEquals(expected, password);
    }

    @Test
    void verifiesReferenceHashUsingStoredIterationCount() {
        byte[] salt = HexFormat.of().parseHex("00112233445566778899aabbccddeeff");
        // Контрольное значение независимо рассчитано через Python hashlib.pbkdf2_hmac.
        byte[] hash =
                HexFormat.of()
                        .parseHex(
                                "bef5ece19ffb27112f5ef6b33db8b3d34a3ea875b2036c0d567bbfacd5dd902c");
        PasswordHash storedHash = new PasswordHash(salt, hash, 600_001);

        assertTrue(hasher.verify("study-password".toCharArray(), storedHash));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rejectsMissingOrEmptyPasswordForHashing(String input) {
        char[] password = input == null ? null : input.toCharArray();

        assertThrows(IllegalArgumentException.class, () -> hasher.hash(password));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void rejectsMissingOrEmptyPasswordForVerification(String input) {
        char[] password = input == null ? null : input.toCharArray();
        PasswordHash storedHash =
                new PasswordHash(
                        new byte[PasswordHash.SALT_LENGTH_BYTES],
                        new byte[PasswordHash.HASH_LENGTH_BYTES],
                        600_000);

        assertThrows(IllegalArgumentException.class, () -> hasher.verify(password, storedHash));
    }

    @Test
    void rejectsMissingStoredHash() {
        assertThrows(
                IllegalArgumentException.class,
                () -> hasher.verify("study-password".toCharArray(), null));
    }
}
