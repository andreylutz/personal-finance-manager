package com.personalfinance.domain.model;

/**
 * Массивы копируются при создании и чтении, чтобы внешние изменения не затрагивали сохранённые
 * данные.
 */
public final class PasswordHash {
    public static final int SALT_LENGTH_BYTES = 16;
    public static final int HASH_LENGTH_BYTES = 32;

    private final byte[] salt;
    private final byte[] hash;
    private final int iterations;

    public PasswordHash(byte[] salt, byte[] hash, int iterations) {
        if (salt == null || salt.length != SALT_LENGTH_BYTES) {
            throw new IllegalArgumentException(
                    "Соль должна содержать " + SALT_LENGTH_BYTES + " байт.");
        }
        if (hash == null || hash.length != HASH_LENGTH_BYTES) {
            throw new IllegalArgumentException(
                    "Хеш должен содержать " + HASH_LENGTH_BYTES + " байт.");
        }
        if (iterations <= 0) {
            throw new IllegalArgumentException("Количество итераций должно быть положительным.");
        }

        this.salt = salt.clone();
        this.hash = hash.clone();
        this.iterations = iterations;
    }

    public byte[] getSalt() {
        return salt.clone();
    }

    public byte[] getHash() {
        return hash.clone();
    }

    public int getIterations() {
        return iterations;
    }
}
