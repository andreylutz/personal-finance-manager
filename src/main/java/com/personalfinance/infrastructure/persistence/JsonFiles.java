package com.personalfinance.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.type.LogicalType;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;

final class JsonFiles {
    private final ObjectMapper mapper;
    private final AtomicFileWriter writer;

    JsonFiles() {
        this(new AtomicFileWriter());
    }

    JsonFiles(AtomicFileWriter writer) {
        this.writer = writer;
        JsonFactory factory =
                JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
        mapper =
                JsonMapper.builder(factory)
                        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                        .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                        .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                        .enable(SerializationFeature.INDENT_OUTPUT)
                        .build();
        mapper.coercionConfigFor(LogicalType.Textual)
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
    }

    <T> Optional<T> read(Path path, Class<T> dataType) {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            T data = mapper.readValue(reader, dataType);
            if (data == null) {
                throw new PersistenceException(
                        "Вместо данных в JSON записан null: " + path.getFileName());
            }
            return Optional.of(data);
        } catch (NoSuchFileException exception) {
            return Optional.empty();
        } catch (JsonProcessingException exception) {
            throw new PersistenceException(
                    "Некорректный формат JSON: " + path.getFileName(), exception);
        } catch (IOException exception) {
            throw new PersistenceException(
                    "Не удалось прочитать файл: " + path.getFileName(), exception);
        }
    }

    void write(Path path, Object data) {
        writer.write(path, encode(data));
    }

    void writePair(Path firstPath, Object firstData, Path secondPath, Object secondData) {
        byte[] first = encode(firstData);
        byte[] second = encode(secondData);
        Optional<byte[]> original;
        try {
            original = readExisting(firstPath);
            readExisting(secondPath);
        } catch (IOException exception) {
            throw new PersistenceException("Не удалось подготовить файлы перевода.", exception);
        }
        writer.write(firstPath, first);
        try {
            writer.write(secondPath, second);
        } catch (RuntimeException failure) {
            try {
                if (original.isPresent()) {
                    writer.write(firstPath, original.orElseThrow());
                } else {
                    Files.deleteIfExists(firstPath);
                }
            } catch (IOException | RuntimeException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
                throw new PersistenceException(
                        "Ошибка записи и отката перевода. Требуется проверить оба файла кошельков.",
                        failure);
            }
            throw failure;
        }
    }

    private Optional<byte[]> readExisting(Path path) throws IOException {
        try {
            return Optional.of(Files.readAllBytes(path));
        } catch (NoSuchFileException exception) {
            return Optional.empty();
        }
    }

    private byte[] encode(Object data) {
        try {
            return (mapper.writeValueAsString(data) + System.lineSeparator())
                    .getBytes(StandardCharsets.UTF_8);
        } catch (JsonProcessingException exception) {
            throw new PersistenceException("Не удалось преобразовать данные в JSON.", exception);
        }
    }
}
