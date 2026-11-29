package com.personalfinance.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalfinance.domain.model.PasswordHash;
import com.personalfinance.domain.model.User;
import com.personalfinance.repository.UserStorage;
import com.personalfinance.security.PasswordHasher;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class JsonUserStorageTest {
    @TempDir Path directory;

    private final ObjectMapper json = new ObjectMapper();

    @Test
    void restoresUsersAndPasswordHashWithoutWritingPlainPassword() throws IOException {
        PasswordHasher hasher = new PasswordHasher();
        char[] password = "storage-test-password".toCharArray();
        User alice = new User(UUID.randomUUID(), "  ALICE  ", hasher.hash(password));
        User bob = createUser("bob");
        UserStorage storage = new JsonUserStorage(directory);

        storage.save(List.of(alice, bob));
        List<User> loaded = new JsonUserStorage(directory).load();

        assertEquals(2, loaded.size());
        assertEquals(alice.getId(), loaded.get(0).getId());
        assertEquals("alice", loaded.get(0).getLogin());
        assertEquals(bob.getId(), loaded.get(1).getId());
        assertArrayEquals(
                alice.getPasswordHash().getSalt(), loaded.get(0).getPasswordHash().getSalt());
        assertArrayEquals(
                alice.getPasswordHash().getHash(), loaded.get(0).getPasswordHash().getHash());
        assertEquals(
                alice.getPasswordHash().getIterations(),
                loaded.get(0).getPasswordHash().getIterations());
        assertTrue(hasher.verify(password, loaded.get(0).getPasswordHash()));
        Arrays.fill(password, '\0');
        String content = Files.readString(userPath(), StandardCharsets.UTF_8);
        assertFalse(content.contains("storage-test-password"));
        assertTrue(json.readTree(content).get("users").get(0).get("salt").isTextual());
        assertTrue(json.readTree(content).get("users").get(0).get("hash").isTextual());
        assertEquals(1, json.readTree(content).get("formatVersion").intValue());
    }

    @Test
    void missingFileReturnsEmptyListWithoutCreatingFiles() {
        assertTrue(new JsonUserStorage(directory).load().isEmpty());
        assertFalse(Files.exists(userPath()));
    }

    @Test
    void emptyRegistryCanBeSavedAndLoaded() {
        UserStorage storage = new JsonUserStorage(directory);

        storage.save(List.of());

        assertTrue(Files.isRegularFile(userPath()));
        assertTrue(new JsonUserStorage(directory).load().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "null",
                "{}",
                "{",
                "{\"formatVersion\":1,\"formatVersion\":1,\"users\":[]}",
                "{\"formatVersion\":1,\"users\":[],\"password\":\"unexpected-plaintext\"}",
                "{\"formatVersion\":2,\"users\":[]}"
            })
    void rejectsInvalidDocumentWithoutReplacingItWithEmptyRegistry(String content)
            throws IOException {
        Files.writeString(userPath(), content, StandardCharsets.UTF_8);

        PersistenceException exception =
                assertThrows(
                        PersistenceException.class, () -> new JsonUserStorage(directory).load());

        assertFalse(exception.getMessage().contains("unexpected-plaintext"));
        assertEquals(content, Files.readString(userPath(), StandardCharsets.UTF_8));
    }

    @ParameterizedTest
    @ValueSource(strings = {"hash"})
    void rejectsMissingRequiredUserField(String field) throws IOException {
        ObjectNode document = savedDocument();
        ((ObjectNode) document.get("users").get(0)).remove(field);
        writeDocument(document);

        assertThrows(PersistenceException.class, () -> new JsonUserStorage(directory).load());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {"salt|\"***\"", "hash|\"AA==\"", "iterations|0", "login|123"})
    void rejectsInvalidUserFields(String field, String value) throws IOException {
        ObjectNode document = savedDocument();
        ((ObjectNode) document.get("users").get(0)).set(field, json.readTree(value));
        writeDocument(document);

        assertThrows(PersistenceException.class, () -> new JsonUserStorage(directory).load());
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "login"})
    void rejectsDuplicateIdentifiersOrNormalizedLogins(String field) throws IOException {
        new JsonUserStorage(directory).save(List.of(createUser("alice"), createUser("bob")));
        ObjectNode document = (ObjectNode) json.readTree(userPath().toFile());
        ArrayNode users = (ArrayNode) document.get("users");
        ObjectNode second = (ObjectNode) users.get(1);
        if (field.equals("login")) {
            second.put("login", "  ALICE  ");
        } else {
            second.set("id", users.get(0).get("id"));
        }
        writeDocument(document);

        assertThrows(PersistenceException.class, () -> new JsonUserStorage(directory).load());
    }

    @Test
    void rejectsInvalidSaveBeforeChangingExistingFile() throws IOException {
        User alice = createUser("alice");
        UserStorage storage = new JsonUserStorage(directory);
        storage.save(List.of(alice));
        String original = Files.readString(userPath(), StandardCharsets.UTF_8);

        assertThrows(
                PersistenceException.class,
                () -> storage.save(List.of(alice, createUser("ALICE"))));
        assertThrows(PersistenceException.class, () -> storage.save(Arrays.asList(alice, null)));
        assertThrows(PersistenceException.class, () -> storage.save(null));

        assertEquals(original, Files.readString(userPath(), StandardCharsets.UTF_8));
        assertEquals(alice.getId(), storage.load().get(0).getId());
    }

    private ObjectNode savedDocument() throws IOException {
        new JsonUserStorage(directory).save(List.of(createUser("alice")));
        return (ObjectNode) json.readTree(userPath().toFile());
    }

    private void writeDocument(ObjectNode document) throws IOException {
        Files.writeString(userPath(), json.writeValueAsString(document), StandardCharsets.UTF_8);
    }

    private Path userPath() {
        return directory.resolve("users.json");
    }

    private User createUser(String login) {
        return new User(
                UUID.randomUUID(),
                login,
                new PasswordHash(
                        new byte[PasswordHash.SALT_LENGTH_BYTES],
                        new byte[PasswordHash.HASH_LENGTH_BYTES],
                        600_000));
    }
}
