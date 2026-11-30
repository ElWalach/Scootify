package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.service.AuthService.RegisterRequest;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthServiceValidationTest {
    private static final String PASSWORD = "correct-horse-battery";

    private static RegisterRequest valid() {
        return new RegisterRequest("Jan Kowalski", "jan@example.com", "+48 123 456 789", PASSWORD, PASSWORD, true, null);
    }

    private static RegisterRequest with(String name, String email, String phone, String pass, String pass2, Boolean tos) {
        return new RegisterRequest(name, email, phone, pass, pass2, tos, false);
    }

    @Test
    void validRequestHasNoErrors() {
        assertTrue(AuthService.validate(valid()).isEmpty());
    }

    @Test
    void imieNazwiskoLength() {
        assertEquals(Set.of("imieNazwisko"), AuthService.validate(with("Ab", "a@b.pl", "123456789", PASSWORD, PASSWORD, true)).keySet());
        assertEquals(Set.of("imieNazwisko"), AuthService.validate(with("x".repeat(81), "a@b.pl", "123456789", PASSWORD, PASSWORD, true)).keySet());
        assertTrue(AuthService.validate(with("Abc", "a@b.pl", "123456789", PASSWORD, PASSWORD, true)).isEmpty());
        assertTrue(AuthService.validate(with("x".repeat(80), "a@b.pl", "123456789", PASSWORD, PASSWORD, true)).isEmpty());
    }

    @Test
    void emailFormat() {
        for (String bad : new String[] {null, "", "plain", "a@b", "a b@c.pl", "@c.pl", "a@@c.pl"}) {
            assertEquals(Set.of("email"), AuthService.validate(with("Jan Kowalski", bad, "123456789", PASSWORD, PASSWORD, true)).keySet(), String.valueOf(bad));
        }
    }

    @Test
    void phoneFormat() {
        for (String bad : new String[] {null, "12345678", "1234567890123456", "12-345-678", "abc123456789", "++48123456789"}) {
            assertEquals(Set.of("telefon"), AuthService.validate(with("Jan Kowalski", "a@b.pl", bad, PASSWORD, PASSWORD, true)).keySet(), String.valueOf(bad));
        }
        for (String ok : new String[] {"123456789", "+48123456789", "123 456 789"}) {
            assertTrue(AuthService.validate(with("Jan Kowalski", "a@b.pl", ok, PASSWORD, PASSWORD, true)).isEmpty(), ok);
        }
    }

    @Test
    void passwordRules() {
        assertEquals(Set.of("haslo"), AuthService.validate(with("Jan Kowalski", "a@b.pl", "123456789", "short-pass1", "short-pass1", true)).keySet());
        assertEquals(Set.of("haslo2"), AuthService.validate(with("Jan Kowalski", "a@b.pl", "123456789", PASSWORD, PASSWORD + "x", true)).keySet());
        assertTrue(AuthService.validate(with("Jan Kowalski", "a@b.pl", "123456789", "123456789012", "123456789012", true)).isEmpty());
    }

    @Test
    void termsMustBeAccepted() {
        for (Boolean tos : new Boolean[] {null, false}) {
            assertEquals(Set.of("akceptacjaRegulaminu"), AuthService.validate(with("Jan Kowalski", "a@b.pl", "123456789", PASSWORD, PASSWORD, tos)).keySet());
        }
    }

    @Test
    void emptyRequestReportsEveryField() {
        Map<String, String> errors = AuthService.validate(new RegisterRequest(null, null, null, null, null, null, null));
        assertEquals(Set.of("imieNazwisko", "email", "telefon", "haslo", "haslo2", "akceptacjaRegulaminu"), errors.keySet());
    }
}
