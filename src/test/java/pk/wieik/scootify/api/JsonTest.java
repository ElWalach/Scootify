package pk.wieik.scootify.api;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JsonTest {
    record Sample(String nazwa, Integer bateria, String opis) {}

    @Test
    void parsesRecords() {
        Sample s = Json.parse("{\"nazwa\":\"Zażółć\",\"bateria\":80}", Sample.class);
        assertEquals("Zażółć", s.nazwa());
        assertEquals(80, s.bateria());
        assertNull(s.opis());
    }

    @Test
    void serialisesNulls() {
        assertEquals("{\"nazwa\":\"x\",\"bateria\":null,\"opis\":null}", Json.toJson(new Sample("x", null, null)));
    }

    @Test
    void malformedOrEmptyBodyIs400() {
        for (String body : new String[] {"{not json", "[1,2]", "", "   ", "null", "{\"nazwa\":\"x\"} trailing"}) {
            ApiException e = assertThrows(ApiException.class, () -> Json.parse(body, Sample.class), body);
            assertEquals(400, e.status());
            assertEquals("WALIDACJA", e.kod());
        }
    }

    @Test
    void errorEnvelopeShape() {
        ApiException e = ApiException.walidacja("Zły", Map.of("email", "Niepoprawny"));
        String json = Json.toJson(new Json.ErrorBody(new Json.Blad(e.kod(), e.komunikat(), e.pola())));
        assertEquals("{\"blad\":{\"kod\":\"WALIDACJA\",\"komunikat\":\"Zły\",\"pola\":{\"email\":\"Niepoprawny\"}}}", json);
    }
}
