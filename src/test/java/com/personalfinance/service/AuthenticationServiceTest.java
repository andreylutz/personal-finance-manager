package com.personalfinance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.personalfinance.domain.model.User;
import com.personalfinance.infrastructure.memory.InMemoryUserRepository;
import com.personalfinance.repository.UserRepository;
import com.personalfinance.security.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;

class AuthenticationServiceTest {
    private final UserRepository repository = new InMemoryUserRepository();
    private final PasswordHasher passwordHasher = new PasswordHasher();
    private final AuthenticationService service =
            new AuthenticationService(repository, passwordHasher);

    @Test
    void startsWithoutAuthenticatedUser() {
        assertTrue(service.getCurrentUser().isEmpty());
    }

    @Test
    void registersUserWithoutStartingSession() {
        User user = service.register("  STUDENT_1  ", password());

        assertEquals("student_1", user.getLogin());
        assertEquals(user.getId(), repository.findByLogin("student_1").orElseThrow().getId());
        assertTrue(passwordHasher.verify(password(), user.getPasswordHash()));
        assertTrue(service.getCurrentUser().isEmpty());
    }

    @Test
    void rejectsDuplicateLoginWithoutReplacingPassword() {
        User original = service.register("student", password());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.register("  STUDENT  ", "another-password".toCharArray()));

        assertEquals(original.getId(), repository.findByLogin("student").orElseThrow().getId());
        assertTrue(service.getCurrentUser().isEmpty());
        assertEquals(original.getId(), service.login("student", password()).getId());
    }

    @Test
    void logsInRegisteredUserUsingNormalizedLogin() {
        User registered = service.register("student", password());

        User authenticated = service.login("  STUDENT  ", password());

        assertEquals(registered.getId(), authenticated.getId());
        assertEquals(registered.getId(), service.getCurrentUser().orElseThrow().getId());
    }

    @Test
    void rejectsWrongPasswordWithoutStartingSessionAndAllowsRetry() {
        User registered = service.register("student", password());

        IllegalArgumentException exception =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> service.login("student", "wrong-password".toCharArray()));

        assertEquals("Неверный логин или пароль.", exception.getMessage());
        assertTrue(service.getCurrentUser().isEmpty());
        assertEquals(registered.getId(), service.login("student", password()).getId());
    }

    @Test
    void rejectsUnknownLoginWithoutStartingSession() {
        IllegalArgumentException exception =
                assertThrows(
                        IllegalArgumentException.class, () -> service.login("unknown", password()));

        assertEquals("Неверный логин или пароль.", exception.getMessage());
        assertTrue(service.getCurrentUser().isEmpty());
    }

    @Test
    void logsOutAndAllowsLoginAsAnotherUser() {
        service.register("alice", password());
        User bob = service.register("bob", "bob-password".toCharArray());
        service.login("alice", password());

        service.logout();
        assertTrue(service.getCurrentUser().isEmpty());
        service.login("bob", "bob-password".toCharArray());

        assertEquals(bob.getId(), service.getCurrentUser().orElseThrow().getId());
    }

    @Test
    void rejectsLoginWhenSessionIsAlreadyActive() {
        User alice = service.register("alice", password());
        service.register("bob", "bob-password".toCharArray());
        service.login("alice", password());

        assertThrows(
                IllegalStateException.class,
                () -> service.login("bob", "bob-password".toCharArray()));
        assertEquals(alice.getId(), service.getCurrentUser().orElseThrow().getId());
    }

    @Test
    void rejectsRegistrationWhenSessionIsAlreadyActive() {
        User alice = service.register("alice", password());
        service.login("alice", password());

        assertThrows(IllegalStateException.class, () -> service.register("bob", password()));
        assertTrue(repository.findByLogin("bob").isEmpty());
        assertEquals(alice.getId(), service.getCurrentUser().orElseThrow().getId());
    }

    @Test
    void rejectsLogoutWhenSessionIsNotActive() {
        assertThrows(IllegalStateException.class, () -> service.logout());
        assertTrue(service.getCurrentUser().isEmpty());
    }

    @Test
    void allowsSameUserToLogInAgainAfterLogout() {
        User registered = service.register("student", password());
        service.login("student", password());
        service.logout();

        User authenticated = service.login("student", password());

        assertEquals(registered.getId(), authenticated.getId());
        assertEquals(registered.getId(), service.getCurrentUser().orElseThrow().getId());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void doesNotRegisterUserWithInvalidPassword(String input) {
        char[] password = input == null ? null : input.toCharArray();

        assertThrows(IllegalArgumentException.class, () -> service.register("student", password));
        assertTrue(repository.findByLogin("student").isEmpty());
        assertTrue(service.getCurrentUser().isEmpty());
    }

    @Test
    void sharesStoredUsersButKeepsServiceSessionsIndependent() {
        AuthenticationService anotherService =
                new AuthenticationService(repository, passwordHasher);
        User registered = service.register("student", password());

        anotherService.login("student", password());
        assertTrue(service.getCurrentUser().isEmpty());
        service.login("student", password());
        anotherService.logout();

        assertEquals(registered.getId(), service.getCurrentUser().orElseThrow().getId());
        assertTrue(anotherService.getCurrentUser().isEmpty());
    }

    @Test
    void rejectsMissingRepository() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AuthenticationService(null, passwordHasher));
    }

    @Test
    void rejectsMissingPasswordHasher() {
        assertThrows(
                IllegalArgumentException.class, () -> new AuthenticationService(repository, null));
    }

    private char[] password() {
        return "study-password".toCharArray();
    }
}
