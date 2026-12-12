package pk.wieik.scootify.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.text.ParseException;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * HS256 access tokens. ISSUER and AUDIENCE must match node-api/src/jwt-service.js, so a token issued by one
 * backend verifies in the other (same secret JWT_SECRET_B64).
 */
public final class JwtService {
    public static final String ISSUER = "scootify-node";
    public static final String AUDIENCE = "scootify-api";
    public static final int VALID_SECONDS = 900;
    public static final String SECRET_NAME = "JWT_SECRET_B64";

    private static final long CLOCK_TOLERANCE_MS = 5_000;
    private static final Pattern BASE64_KEY = Pattern.compile("[A-Za-z0-9+/]{43}=");
    private static final Pattern SUBJECT = Pattern.compile("[1-9][0-9]*");

    /** Loaded lazily on first issue/verify, so the app starts without JWT_SECRET_B64. */
    private static byte[] cachedKey;

    private JwtService() {}

    /** Thrown by {@link #verify} for any token that must be answered with 401. */
    public static final class InvalidTokenException extends Exception {
        public InvalidTokenException(String reason, Throwable cause) {
            super(reason, cause);
        }
    }

    public static String issue(int userId, int uprawnienia) throws JOSEException {
        Date now = new Date();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .subject(String.valueOf(userId))
                .claim("uprawnienia", uprawnienia)
                .issueTime(now)
                .expirationTime(new Date(now.getTime() + VALID_SECONDS * 1000L))
                .jwtID(UUID.randomUUID().toString())
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(), claims);
        jwt.sign(new MACSigner(key()));
        return jwt.serialize();
    }

    /** Returns the user id (sub) of a valid token; throws {@link InvalidTokenException} otherwise. */
    public static int verify(String token) throws InvalidTokenException {
        if (token == null) throw new InvalidTokenException("missing token", null);
        try {
            SignedJWT jwt = SignedJWT.parse(token);
            if (!JWSAlgorithm.HS256.equals(jwt.getHeader().getAlgorithm())) {
                throw new InvalidTokenException("alg is not HS256", null);
            }
            if (!jwt.verify(new MACVerifier(key()))) {
                throw new InvalidTokenException("bad signature", null);
            }
            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            if (!ISSUER.equals(claims.getIssuer())) throw new InvalidTokenException("bad iss", null);
            if (claims.getAudience() == null || !claims.getAudience().contains(AUDIENCE)) {
                throw new InvalidTokenException("bad aud", null);
            }
            Date exp = claims.getExpirationTime();
            if (exp == null || exp.getTime() <= System.currentTimeMillis() - CLOCK_TOLERANCE_MS) {
                throw new InvalidTokenException("expired or no exp", null);
            }
            String sub = claims.getSubject();
            if (sub == null || !SUBJECT.matcher(sub).matches()) throw new InvalidTokenException("bad sub", null);
            return Integer.parseInt(sub);
        } catch (ParseException | JOSEException | NumberFormatException ex) {
            throw new InvalidTokenException("malformed token", ex);
        }
    }

    /** Clears the cached key so the next call re-reads JWT_SECRET_B64 (tests only). */
    static synchronized void resetForTests() {
        cachedKey = null;
    }

    private static synchronized byte[] key() {
        if (cachedKey == null) cachedKey = loadKey();
        return cachedKey;
    }

    /** Same lookup order as Database: system property, then environment variable. */
    private static byte[] loadKey() {
        String encoded = System.getProperty(SECRET_NAME);
        if (encoded == null || encoded.isBlank()) encoded = System.getenv(SECRET_NAME);
        if (encoded == null || !BASE64_KEY.matcher(encoded).matches()) {
            throw new IllegalStateException("Ustaw JWT_SECRET_B64 jako Base64 32 losowych bajtów");
        }
        byte[] secret = Base64.getDecoder().decode(encoded);
        if (secret.length != 32 || !Base64.getEncoder().encodeToString(secret).equals(encoded)) {
            throw new IllegalStateException("JWT_SECRET_B64 ma niepoprawny format");
        }
        return secret;
    }
}
