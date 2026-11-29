package com.personalfinance.security;

import com.personalfinance.domain.model.PasswordHash;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Не сохраняет и не изменяет исходный массив пароля. Вызывающий код очищает этот массив после
 * использования.
 */
public final class PasswordHasher {
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int ITERATIONS = 600_000;

    private final SecureRandom secureRandom = new SecureRandom();

    public PasswordHash hash(char[] password) {
        validatePassword(password);

        byte[] salt = new byte[PasswordHash.SALT_LENGTH_BYTES];
        secureRandom.nextBytes(salt);
        byte[] hash = deriveHash(password, salt, ITERATIONS);
        try {
            return new PasswordHash(salt, hash, ITERATIONS);
        } finally {
            Arrays.fill(hash, (byte) 0);
        }
    }

    public boolean verify(char[] password, PasswordHash storedHash) {
        validatePassword(password);
        if (storedHash == null) {
            throw new IllegalArgumentException("Хеш пароля не задан.");
        }

        byte[] actualHash = deriveHash(password, storedHash.getSalt(), storedHash.getIterations());
        try {
            return MessageDigest.isEqual(storedHash.getHash(), actualHash);
        } finally {
            Arrays.fill(actualHash, (byte) 0);
        }
    }

    private byte[] deriveHash(char[] password, byte[] salt, int iterations) {
        PBEKeySpec keySpec =
                new PBEKeySpec(
                        password, salt, iterations, PasswordHash.HASH_LENGTH_BYTES * Byte.SIZE);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(keySpec).getEncoded();
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Не удалось обработать пароль.", exception);
        } finally {
            keySpec.clearPassword();
        }
    }

    private void validatePassword(char[] password) {
        if (password == null || password.length == 0) {
            throw new IllegalArgumentException("Пароль не должен быть пустым.");
        }
    }
}
