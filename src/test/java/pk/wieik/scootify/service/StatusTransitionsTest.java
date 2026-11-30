package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatusTransitionsTest {
    @ParameterizedTest(name = "{0} -> {1} allowed")
    @CsvSource({
            "dostepna, zarezerwowana", "dostepna, w_uzyciu", "dostepna, do_naladowania", "dostepna, w_serwisie",
            "w_uzyciu, dostepna", "w_uzyciu, do_naladowania",
            "do_naladowania, dostepna", "do_naladowania, w_serwisie",
            "w_serwisie, dostepna", "w_serwisie, do_naladowania",
            "zarezerwowana, dostepna", "zarezerwowana, w_uzyciu"})
    void allowedTransitions(String from, String to) {
        assertTrue(StatusTransitions.isAllowed(from, to));
    }

    @ParameterizedTest(name = "{0} -> {1} rejected")
    @CsvSource({
            "dostepna, dostepna",
            "w_uzyciu, w_uzyciu", "w_uzyciu, w_serwisie", "w_uzyciu, zarezerwowana",
            "do_naladowania, do_naladowania", "do_naladowania, w_uzyciu", "do_naladowania, zarezerwowana",
            "w_serwisie, w_serwisie", "w_serwisie, w_uzyciu", "w_serwisie, zarezerwowana",
            "zarezerwowana, zarezerwowana", "zarezerwowana, do_naladowania", "zarezerwowana, w_serwisie"})
    void rejectedTransitions(String from, String to) {
        assertFalse(StatusTransitions.isAllowed(from, to));
    }

    @Test
    void unknownStatusesAreNeverAllowed() {
        assertFalse(StatusTransitions.isAllowed("zepsuta", "dostepna"));
        assertFalse(StatusTransitions.isAllowed("dostepna", "zepsuta"));
        assertTrue(StatusTransitions.allowedFrom("zepsuta").isEmpty());
        assertFalse(StatusTransitions.isStatus("zepsuta"));
        assertFalse(StatusTransitions.isStatus(null));
    }

    @Test
    void knowsAllFiveStatuses() {
        assertEquals(Set.of("dostepna", "zarezerwowana", "w_uzyciu", "do_naladowania", "w_serwisie"),
                StatusTransitions.all());
        assertEquals(Set.of("dostepna", "do_naladowania"), StatusTransitions.allowedFrom("w_uzyciu"));
    }
}
