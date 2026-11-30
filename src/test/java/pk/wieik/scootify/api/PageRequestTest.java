package pk.wieik.scootify.api;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageRequestTest {
    @Test
    void defaults() {
        PageRequest r = PageRequest.parse(null, "");
        assertEquals(new PageRequest(1, 20), r);
        assertEquals(0, r.offset());
    }

    @Test
    void validValuesAndOffset() {
        PageRequest r = PageRequest.parse("3", "100");
        assertEquals(3, r.strona());
        assertEquals(100, r.liczba());
        assertEquals(200, r.offset());
    }

    @Test
    void rejectsOutOfRangeAndNonNumeric() {
        for (String[] bad : new String[][] {{"0", "20"}, {"-1", null}, {"abc", null}, {null, "0"}, {null, "101"}, {null, "1.5"}}) {
            ApiException e = assertThrows(ApiException.class, () -> PageRequest.parse(bad[0], bad[1]));
            assertEquals(400, e.status());
            assertEquals("WALIDACJA", e.kod());
        }
    }

    @Test
    void reportsEveryInvalidField() {
        ApiException e = assertThrows(ApiException.class, () -> PageRequest.parse("0", "500"));
        assertTrue(e.pola().containsKey("strona"));
        assertTrue(e.pola().containsKey("liczba"));
    }

    @Test
    void pageSerialisesWithPolishFieldNames() {
        String json = Json.toJson(Page.of(List.of("a"), new PageRequest(2, 1), 5));
        assertEquals("{\"elementy\":[\"a\"],\"strona\":2,\"liczba\":1,\"razem\":5}", json);
    }
}
