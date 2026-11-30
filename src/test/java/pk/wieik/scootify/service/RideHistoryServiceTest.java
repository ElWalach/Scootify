package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.repository.RideHistoryRepository;
import pk.wieik.scootify.repository.ZoneRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RideHistoryServiceTest {
    private static RideHistoryService at(String instant) {
        Clock clock = Clock.fixed(Instant.parse(instant), ZoneId.of("Europe/Warsaw"));
        return new RideHistoryService(new RideHistoryRepository(), new ZoneRepository(), clock);
    }

    @Test
    void periodBoundsAreCalendarMonths() {
        RideHistoryService service = at("2026-11-30T10:00:00Z");
        assertArrayEquals(new String[] {"2026-11-01T00:00:00", "2026-12-01T00:00:00"}, service.range("ten_miesiac"));
        assertArrayEquals(new String[] {"2026-10-01T00:00:00", "2026-11-01T00:00:00"},
                service.range("poprzedni_miesiac"));
    }

    @Test
    void previousMonthWrapsOverTheYearBoundary() {
        RideHistoryService service = at("2026-01-15T10:00:00Z");
        assertArrayEquals(new String[] {"2025-12-01T00:00:00", "2026-01-01T00:00:00"},
                service.range("poprzedni_miesiac"));
        assertArrayEquals(new String[] {"2026-01-01T00:00:00", "2026-02-01T00:00:00"}, service.range("ten_miesiac"));
    }

    @Test
    void allCoversEverythingAndUnknownIsRejected() {
        RideHistoryService service = at("2026-11-30T10:00:00Z");
        String[] all = service.range("wszystkie");
        assertEquals("0000-01-01T00:00:00", all[0]);
        ApiException e = assertThrows(ApiException.class, () -> service.range("zawsze"));
        assertEquals(400, e.status());
        assertEquals(true, e.pola().containsKey("okres"));
    }
}
