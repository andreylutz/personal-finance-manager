package com.personalfinance.infrastructure.persistence;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

final class AtomicFileWriter {
    private final FileMover mover;

    AtomicFileWriter() {
        this(
                (source, target) ->
                        Files.move(
                                source,
                                target,
                                StandardCopyOption.ATOMIC_MOVE,
                                StandardCopyOption.REPLACE_EXISTING));
    }

    AtomicFileWriter(FileMover mover) {
        this.mover = mover;
    }

    void write(Path target, byte[] content) {
        Path temporary = null;
        try {
            Files.createDirectories(target.getParent());
            temporary =
                    Files.createTempFile(target.getParent(), "." + target.getFileName(), ".tmp");
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(content);
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            mover.move(temporary, target);
        } catch (IOException | RuntimeException exception) {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException cleanupFailure) {
                    exception.addSuppressed(cleanupFailure);
                }
            }
            throw new PersistenceException(
                    "Не удалось атомарно записать файл: " + target.getFileName(), exception);
        }
    }
}
