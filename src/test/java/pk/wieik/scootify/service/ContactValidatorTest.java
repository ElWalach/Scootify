package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.api.ApiException;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ContactValidatorTest {
    private static final String MESSAGE = "Dzień dobry, mam pytanie.";

    @Test
    void trimsAndAcceptsValidInput() {
        var c = ContactValidator.validate("  Anna ", " anna@example.com ", "  " + MESSAGE + "  ");
        assertEquals(new ContactValidator.Contact("Anna", "anna@example.com", MESSAGE), c);
    }

    @Test
    void boundariesAreInclusive() {
        ContactValidator.validate("a".repeat(80), "a@b.pl", "x".repeat(10));
        ContactValidator.validate("a", "a".repeat(120 - "@b.pl".length()) + "@b.pl", "x".repeat(2000));
    }

    @Test
    void reportsEveryInvalidFieldAtOnce() {
        ApiException e = assertThrows(ApiException.class, () -> ContactValidator.validate(null, "nie-email", "krótko"));
        assertEquals(400, e.status());
        assertEquals("WALIDACJA", e.kod());
        assertEquals(Set.of("imie", "email", "wiadomosc"), e.pola().keySet());
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertField("imie", "a".repeat(81), "a@b.pl", MESSAGE);
        assertField("imie", "   ", "a@b.pl", MESSAGE);
        assertField("email", "Anna", "a".repeat(116) + "@b.pl", MESSAGE);
        assertField("email", "Anna", "a@b", MESSAGE);
        assertField("email", "Anna", "a b@c.pl", MESSAGE);
        assertField("wiadomosc", "Anna", "a@b.pl", "x".repeat(9));
        assertField("wiadomosc", "Anna", "a@b.pl", "x".repeat(2001));
    }

    private static void assertField(String field, String imie, String email, String wiadomosc) {
        ApiException e = assertThrows(ApiException.class, () -> ContactValidator.validate(imie, email, wiadomosc));
        assertEquals(Set.of(field), e.pola().keySet());
    }
}
