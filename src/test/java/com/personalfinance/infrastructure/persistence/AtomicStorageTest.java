package com.personalfinance.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AtomicStorageTest {
    @TempDir Path directory;

    @Test
    void failedReplacementPreservesOriginalAndRemovesTemporaryFile() throws IOException {
        Path target = directory.resolve("wallet.json");
        Files.writeString(target, "original");
        AtomicFileWriter writer =
                new AtomicFileWriter(
                        (source, destination) -> {
                            throw new IOException("Тестовый сбой замены.");
                        });

        assertThrows(PersistenceException.class, () -> writer.write(target, bytes("new")));

        assertEquals("original", Files.readString(target));
        try (var files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void replacesFileOnlyWithCompleteNewContent() throws IOException {
        Path target = directory.resolve("nested/wallet.json");
        AtomicFileWriter writer = new AtomicFileWriter();
        writer.write(target, bytes("first"));
        writer.write(target, bytes("Вторая полная запись"));

        assertEquals("Вторая полная запись", Files.readString(target));
        try (var files = Files.list(target.getParent())) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void inaccessibleDirectoryIsReportedWithoutReplacingIt() throws IOException {
        Path blockedParent = directory.resolve("file-instead-of-directory");
        Files.writeString(blockedParent, "keep");

        assertThrows(
                PersistenceException.class,
                () ->
                        new AtomicFileWriter()
                                .write(blockedParent.resolve("wallet.json"), bytes("new")));

        assertEquals("keep", Files.readString(blockedParent));
    }

    @Test
    void failedSecondWriteRollsBackFirstFileExactly() throws IOException {
        Path sender = directory.resolve("sender.json");
        Path recipient = directory.resolve("recipient.json");
        byte[] original = bytes("{ \"old\": 1 }\n");
        Files.write(sender, original);
        Files.writeString(recipient, "recipient-original");
        AtomicInteger moves = new AtomicInteger();
        JsonFiles files = failingFiles(moves, false);

        assertThrows(
                PersistenceException.class,
                () -> files.writePair(sender, Map.of("new", 2), recipient, Map.of("new", 3)));

        assertArrayEquals(original, Files.readAllBytes(sender));
        assertEquals("recipient-original", Files.readString(recipient));
        assertEquals(3, moves.get());
    }

    @Test
    void rollbackRemovesFirstFileWhenItDidNotExistBefore() {
        Path sender = directory.resolve("sender.json");
        Path recipient = directory.resolve("recipient.json");
        JsonFiles files = failingFiles(new AtomicInteger(), false);

        assertThrows(
                PersistenceException.class,
                () -> files.writePair(sender, Map.of("new", 2), recipient, Map.of("new", 3)));

        assertFalse(Files.exists(sender));
        assertFalse(Files.exists(recipient));
    }

    @Test
    void reportsRollbackFailureInsteadOfClaimingSuccessfulRecovery() throws IOException {
        Path sender = directory.resolve("sender.json");
        Files.writeString(sender, "original");
        JsonFiles files = failingFiles(new AtomicInteger(), true);

        PersistenceException failure =
                assertThrows(
                        PersistenceException.class,
                        () ->
                                files.writePair(
                                        sender,
                                        Map.of("new", 2),
                                        directory.resolve("recipient.json"),
                                        Map.of("new", 3)));

        assertTrue(failure.getMessage().contains("Ошибка записи и отката"));
        assertEquals(1, failure.getCause().getSuppressed().length);
    }

    private JsonFiles failingFiles(AtomicInteger moves, boolean failRollback) {
        return new JsonFiles(
                new AtomicFileWriter(
                        (source, target) -> {
                            int attempt = moves.incrementAndGet();
                            if (attempt == 2 || (failRollback && attempt == 3)) {
                                throw new IOException("Тестовая ошибка записи.");
                            }
                            Files.move(
                                    source,
                                    target,
                                    StandardCopyOption.ATOMIC_MOVE,
                                    StandardCopyOption.REPLACE_EXISTING);
                        }));
    }

    private byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
