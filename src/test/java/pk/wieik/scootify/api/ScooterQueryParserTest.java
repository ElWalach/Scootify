package pk.wieik.scootify.api;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.repository.ScooterQuery;
import pk.wieik.scootify.repository.ScooterQuery.Sort;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScooterQueryParserTest {
    private static Map<String, String[]> params(String... keyValues) {
        Map<String, String[]> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) map.merge(keyValues[i], new String[] {keyValues[i + 1]},
                (a, b) -> java.util.stream.Stream.concat(java.util.Arrays.stream(a), java.util.Arrays.stream(b))
                        .toArray(String[]::new));
        return map;
    }

    private static Map<String, String> errors(String... keyValues) {
        return assertThrows(ApiException.class, () -> ScooterQueryParser.parse(params(keyValues))).pola();
    }

    @Test
    void defaultsWhenNoParameters() {
        ScooterQuery q = ScooterQueryParser.parse(params());
        assertTrue(q.statusy().isEmpty());
        assertEquals(Sort.ID, q.sort());
        assertEquals(1, q.strona());
        assertEquals(20, q.liczba());
        assertTrue(!q.hasPoint() && !q.hasBox());
    }

    @Test
    void statusAcceptsRepeatedAndCommaSeparatedValues() {
        ScooterQuery q = ScooterQueryParser.parse(
                params("status", "dostepna", "status", "do_naladowania,w_serwisie", "status", "dostepna"));
        assertEquals(List.of("dostepna", "do_naladowania", "w_serwisie"), q.statusy());
    }

    @Test
    void parsesAllFilters() {
        ScooterQuery q = ScooterQueryParser.parse(params("bateriaOd", "10", "bateriaDo", "90", "strefa", "3",
                "model", "2", "q", " sc-0 ", "lat", "52.2", "lng", "21.0", "promien", "500", "sort", "-bateria",
                "strona", "2", "liczba", "5"));
        assertEquals(10, q.bateriaOd());
        assertEquals(90, q.bateriaDo());
        assertEquals(3, q.strefaId());
        assertEquals(2, q.modelId());
        assertEquals("sc-0", q.prefiksKodu());
        assertEquals(52.2, q.lat());
        assertEquals(500, q.promien());
        assertEquals(Sort.BATERIA_MALEJACO, q.sort());
        assertEquals(5, q.offset());
    }

    @Test
    void invalidValuesAreReportedPerField() {
        assertTrue(errors("status", "dostepna,zepsuta").containsKey("status"));
        assertTrue(errors("bateriaOd", "-1").containsKey("bateriaOd"));
        assertTrue(errors("bateriaDo", "101").containsKey("bateriaDo"));
        assertTrue(errors("bateriaOd", "abc").containsKey("bateriaOd"));
        assertTrue(errors("bateriaOd", "80", "bateriaDo", "20").containsKey("bateriaOd"));
        assertTrue(errors("strefa", "0").containsKey("strefa"));
        assertTrue(errors("model", "x").containsKey("model"));
        assertTrue(errors("sort", "cena").containsKey("sort"));
        assertTrue(errors("q", "x".repeat(51)).containsKey("q"));
        assertTrue(errors("lat", "91", "lng", "0").containsKey("lat"));
        assertTrue(errors("lat", "NaN", "lng", "0").containsKey("lat"));
    }

    @Test
    void pagingErrorsAreMergedWithOtherErrors() {
        Map<String, String> pola = errors("strona", "0", "liczba", "101", "status", "x");
        assertEquals(java.util.Set.of("status", "strona", "liczba"), pola.keySet());
    }

    @Test
    void referencePointRules() {
        assertTrue(errors("lat", "52").containsKey("lng"));
        assertTrue(errors("lng", "21").containsKey("lat"));
        assertTrue(errors("promien", "100").containsKey("promien"));
        assertTrue(errors("promien", "0", "lat", "52", "lng", "21").containsKey("promien"));
        assertTrue(errors("sort", "odleglosc").containsKey("sort"));
        ScooterQuery ok = ScooterQueryParser.parse(params("lat", "52", "lng", "21", "sort", "odleglosc"));
        assertEquals(Sort.ODLEGLOSC, ok.sort());
        assertNull(ok.promien());
    }

    @Test
    void boundingBoxRules() {
        assertTrue(errors("minLat", "1", "maxLat", "2").containsKey("minLat"));
        assertTrue(errors("minLat", "5", "maxLat", "2", "minLng", "1", "maxLng", "2").containsKey("minLat"));
        assertTrue(ScooterQueryParser.parse(params("minLat", "1", "maxLat", "2", "minLng", "3", "maxLng", "4")).hasBox());
    }

    @Test
    void blankParametersAreIgnored() {
        ScooterQuery q = ScooterQueryParser.parse(params("status", "", "q", " ", "strefa", "", "sort", ""));
        assertTrue(q.statusy().isEmpty());
        assertNull(q.prefiksKodu());
        assertNull(q.strefaId());
    }
}
