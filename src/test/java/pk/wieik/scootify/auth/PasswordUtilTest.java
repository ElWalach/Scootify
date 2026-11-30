package pk.wieik.scootify.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordUtilTest {
    @Test
    void hashAndVerifyRoundTripWithDifferentSalts() {
        String h1 = PasswordUtil.hashPassword("correct horse battery");
        String h2 = PasswordUtil.hashPassword("correct horse battery");
        assertTrue(h1.startsWith("pbkdf2_sha256$"));
        assertTrue(PasswordUtil.verifyPassword("correct horse battery", h1));
        assertFalse(PasswordUtil.verifyPassword("wrong password!!", h1));
        assertNotEquals(h1, h2);
        assertTrue(PasswordUtil.verifyPassword("correct horse battery", h2));
    }

    @Test
    void malformedStoredValuesAreRejected() {
        assertFalse(PasswordUtil.verifyPassword("x", null));
        assertFalse(PasswordUtil.verifyPassword(null, "pbkdf2_sha256$1$a$b"));
        assertFalse(PasswordUtil.verifyPassword("x", ""));
        assertFalse(PasswordUtil.verifyPassword("x", "plaintext"));
        assertFalse(PasswordUtil.verifyPassword("x", "md5$1$AAAA$BBBB"));
        assertFalse(PasswordUtil.verifyPassword("x", "pbkdf2_sha256$abc$AAAA$BBBB"));
        assertFalse(PasswordUtil.verifyPassword("x", "pbkdf2_sha256$600000$!!!$???"));
        assertFalse(PasswordUtil.verifyPassword("x", "pbkdf2_sha256$600000$AAAA$BBBB"));
    }

    @Test
    void blankPasswordCannotBeHashed() {
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(" "));
        assertThrows(IllegalArgumentException.class, () -> PasswordUtil.hashPassword(null));
    }
}
