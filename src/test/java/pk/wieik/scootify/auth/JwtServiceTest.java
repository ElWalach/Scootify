package pk.wieik.scootify.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class JwtServiceTest {
    private static final byte[] KEY = filled(32, (byte) 7);
    private static final String SECRET_B64 = Base64.getEncoder().encodeToString(KEY);

    @BeforeEach
    void setUp() {
        System.setProperty(JwtService.SECRET_NAME, SECRET_B64);
        JwtService.resetForTests();
    }

    @AfterEach
    void tearDown() {
        System.clearProperty(JwtService.SECRET_NAME);
        JwtService.resetForTests();
    }

    @Test
    void issueThenVerifyReturnsUserId() throws Exception {
        String token = JwtService.issue(42, 2);
        assertEquals(42, JwtService.verify(token));

        String[] parts = token.split("\\.");
        assertEquals(3, parts.length);
        JsonObject header = json(parts[0]);
        assertEquals("HS256", header.get("alg").getAsString());
        assertEquals("JWT", header.get("typ").getAsString());
        JsonObject payload = json(parts[1]);
        assertEquals(JwtService.ISSUER, payload.get("iss").getAsString());
        assertEquals(JwtService.AUDIENCE, payload.get("aud").getAsString());
        assertEquals("42", payload.get("sub").getAsString());
        assertEquals(2, payload.get("uprawnienia").getAsInt());
        assertTrue(payload.has("iat"));
        assertTrue(payload.has("jti"));
        assertEquals(payload.get("iat").getAsLong() + JwtService.VALID_SECONDS, payload.get("exp").getAsLong(), 2);
    }

    @Test
    void tokenSignedWithOtherKeyIsRejected() {
        String forged = token("HS256", "HmacSHA256", filled(32, (byte) 9), payload(JwtService.ISSUER, JwtService.AUDIENCE, "7", nowSec() + 900));
        assertRejected(forged);
    }

    @Test
    void tamperedPayloadIsRejected() throws Exception {
        String[] parts = JwtService.issue(42, 0).split("\\.");
        String payload = parts[1];
        int mid = payload.length() / 2;
        char replacement = payload.charAt(mid) == 'A' ? 'B' : 'A';
        String tampered = parts[0] + "." + payload.substring(0, mid) + replacement + payload.substring(mid + 1) + "." + parts[2];
        assertRejected(tampered);
    }

    @Test
    void algNoneIsRejected() {
        String header = b64url("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String body = b64url(payload(JwtService.ISSUER, JwtService.AUDIENCE, "7", nowSec() + 900).getBytes(StandardCharsets.UTF_8));
        assertRejected(header + "." + body + ".");
    }

    @Test
    void hs384TokenIsRejectedBecauseAlgMustBeHs256() {
        String token = token("HS384", "HmacSHA384", filled(48, (byte) 7), payload(JwtService.ISSUER, JwtService.AUDIENCE, "7", nowSec() + 900));
        assertRejected(token);
    }

    @Test
    void expiredMoreThanToleranceIsRejected() {
        String token = token("HS256", "HmacSHA256", KEY, payload(JwtService.ISSUER, JwtService.AUDIENCE, "7", nowSec() - 60));
        assertRejected(token);
    }

    @Test
    void expiredWithinFiveSecondToleranceIsAccepted() throws Exception {
        String token = token("HS256", "HmacSHA256", KEY, payload(JwtService.ISSUER, JwtService.AUDIENCE, "7", nowSec() - 2));
        assertEquals(7, JwtService.verify(token));
    }

    @Test
    void wrongIssuerAudienceOrSubjectIsRejected() {
        long exp = nowSec() + 900;
        assertRejected(token("HS256", "HmacSHA256", KEY, payload("evil", JwtService.AUDIENCE, "7", exp)));
        assertRejected(token("HS256", "HmacSHA256", KEY, payload(JwtService.ISSUER, "other-api", "7", exp)));
        assertRejected(token("HS256", "HmacSHA256", KEY, payload(JwtService.ISSUER, JwtService.AUDIENCE, null, exp)));
        assertRejected(token("HS256", "HmacSHA256", KEY, payload(JwtService.ISSUER, JwtService.AUDIENCE, "0", exp)));
        assertRejected(token("HS256", "HmacSHA256", KEY, payload(JwtService.ISSUER, JwtService.AUDIENCE, "abc", exp)));
    }

    @Test
    void tokenBuiltLikeNodeJsonwebtokenVerifies() throws Exception {
        // Hand-built exactly like jsonwebtoken (node-api), no Nimbus involved.
        long now = nowSec();
        String payloadJson = "{\"uprawnienia\":2,\"iat\":" + now + ",\"exp\":" + (now + 900)
                + ",\"aud\":\"scootify-api\",\"iss\":\"scootify-node\",\"sub\":\"7\",\"jti\":\"" + UUID.randomUUID() + "\"}";
        String token = token("HS256", "HmacSHA256", KEY, payloadJson);
        assertEquals(7, JwtService.verify(token));
    }

    @Test
    void missingSecretIsReportedOnIssue() {
        assumeTrue(System.getenv("JWT_SECRET_B64") == null); // env fallback would make this unreachable
        System.clearProperty(JwtService.SECRET_NAME);
        JwtService.resetForTests();
        assertThrows(IllegalStateException.class, () -> JwtService.issue(1, 0));
    }

    @Test
    void malformedSecretIsRejected() {
        String[] malformed = {
                "abc",
                Base64.getEncoder().encodeToString(new byte[16]),
                "A".repeat(42) + "B=",
        };
        for (String value : malformed) {
            System.setProperty(JwtService.SECRET_NAME, value);
            JwtService.resetForTests();
            assertThrows(IllegalStateException.class, () -> JwtService.issue(1, 0), value);
        }
    }

    private static void assertRejected(String token) {
        assertThrows(JwtService.InvalidTokenException.class, () -> JwtService.verify(token));
    }

    private static String payload(String iss, String aud, String sub, long exp) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"uprawnienia\":2,\"iat\":").append(nowSec()).append(",\"exp\":").append(exp)
                .append(",\"jti\":\"").append(UUID.randomUUID()).append('"');
        if (iss != null) sb.append(",\"iss\":\"").append(iss).append('"');
        if (aud != null) sb.append(",\"aud\":\"").append(aud).append('"');
        if (sub != null) sb.append(",\"sub\":\"").append(sub).append('"');
        return sb.append('}').toString();
    }

    private static String token(String alg, String macAlg, byte[] key, String payloadJson) {
        try {
            String header = b64url(("{\"alg\":\"" + alg + "\",\"typ\":\"JWT\"}").getBytes(StandardCharsets.UTF_8));
            String signingInput = header + "." + b64url(payloadJson.getBytes(StandardCharsets.UTF_8));
            Mac mac = Mac.getInstance(macAlg);
            mac.init(new SecretKeySpec(key, macAlg));
            return signingInput + "." + b64url(mac.doFinal(signingInput.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static JsonObject json(String part) {
        return JsonParser.parseString(new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static String b64url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static long nowSec() {
        return Instant.now().getEpochSecond();
    }

    private static byte[] filled(int length, byte value) {
        byte[] bytes = new byte[length];
        Arrays.fill(bytes, value);
        return bytes;
    }
}
