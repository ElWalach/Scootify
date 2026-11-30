package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.repository.AdminStatsRepository.RentalFilter;
import pk.wieik.scootify.service.AdminRentalsService.Params;

import static org.junit.jupiter.api.Assertions.*;

class AdminRentalsFilterTest {
    private static Params p(String status, String q, String od, String doDnia, String sort) {
        return new Params(status, q, od, doDnia, sort);
    }

    @Test
    void defaultsToNewestFirstWithoutFilters() {
        RentalFilter f = AdminRentalsService.filter(p(null, " ", "", null, null));
        assertNull(f.status());
        assertNull(f.q());
        assertNull(f.from());
        assertEquals("rozpoczecie", f.sort());
        assertTrue(f.descending());
    }

    @Test
    void datesBecomeInclusiveDayRange() {
        RentalFilter f = AdminRentalsService.filter(p("zakonczony", " anna ", "2025-03-10", "2025-03-12", "koszt"));
        assertEquals("2025-03-10T00:00:00", f.from());
        assertEquals("2025-03-13T00:00:00", f.toExclusive());
        assertEquals("anna", f.q());
        assertEquals("koszt", f.sort());
        assertFalse(f.descending());
        assertTrue(AdminRentalsService.filter(p(null, null, null, null, "-czas")).descending());
    }

    @Test
    void invalidParametersReportEveryField() {
        ApiException e = assertThrows(ApiException.class,
                () -> AdminRentalsService.filter(p("wstrzymany", "x".repeat(101), "10.03.2025", null, "kod_qr; DROP")));
        assertEquals(400, e.status());
        assertEquals(java.util.Set.of("status", "q", "od", "sort"), e.pola().keySet());
    }

    @Test
    void rejectsReversedRange() {
        ApiException e = assertThrows(ApiException.class,
                () -> AdminRentalsService.filter(p(null, null, "2025-03-12", "2025-03-10", null)));
        assertTrue(e.pola().containsKey("od"));
    }

    @Test
    void numberIsZeroPaddedToSixDigits() {
        assertEquals("W-000123", AdminRentalsService.numer(123));
        assertEquals("W-000001", AdminRentalsService.numer(1));
    }
}
