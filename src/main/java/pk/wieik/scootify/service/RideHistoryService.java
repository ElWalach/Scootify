package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.repository.RideHistoryRepository;
import pk.wieik.scootify.repository.RideHistoryRepository.RideRow;
import pk.wieik.scootify.repository.RideHistoryRepository.Totals;
import pk.wieik.scootify.repository.ZoneRepository;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

/** {@code GET /api/me/rides}: period filter, summary and the zone names of start and end. */
public class RideHistoryService {
    public record Hulajnoga(int id, String kodQr) {}

    public record RideListItem(int id, String rozpoczecie, String zakonczenie, Long czasSek, double dystansKm,
                               double koszt, double oplataDodatkowa, String status, Hulajnoga hulajnoga,
                               String skad, String dokad) {}

    public record Summary(long liczba, double km, double kwota) {}

    public record RideHistory(List<RideListItem> elementy, int strona, int liczba, long razem, Summary podsumowanie) {}

    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final String EPOCH = "0000-01-01T00:00:00";
    private static final String FOREVER = "9999-01-01T00:00:00";
    static final String DEFAULT_PERIOD = "ten_miesiac";

    private final RideHistoryRepository rides;
    private final ZoneRepository zones;
    private final Clock clock;

    public RideHistoryService() {
        this(new RideHistoryRepository(), new ZoneRepository(), Clock.system(ZoneId.of("Europe/Warsaw")));
    }

    public RideHistoryService(RideHistoryRepository rides, ZoneRepository zones, Clock clock) {
        this.rides = rides;
        this.zones = zones;
        this.clock = clock;
    }

    public RideHistory history(int userId, String period, PageRequest page) throws SQLException {
        String[] range = range(period == null || period.isBlank() ? DEFAULT_PERIOD : period);
        Totals totals = rides.totals(userId, range[0], range[1]);
        List<RideRow> rows = rides.find(userId, range[0], range[1], page.offset(), page.liczba());
        ZoneLocator locator = new ZoneLocator(zones.find("parkowanie"));
        List<RideListItem> items = rows.stream().map(r -> new RideListItem(r.id(), r.rozpoczecie(),
                r.zakonczenie(), seconds(r.rozpoczecie(), r.zakonczenie()), Money.round(r.dystansKm()),
                Money.round(r.koszt()), Money.round(r.oplataDodatkowa()), r.status(),
                new Hulajnoga(r.hulajnogaId(), r.kodQr()), locator.nameFor(r.startSzer(), r.startDl()),
                locator.nameFor(r.koniecSzer(), r.koniecDl()))).toList();
        Page<RideListItem> paged = Page.of(items, page, totals.liczba());
        return new RideHistory(paged.elementy(), paged.strona(), paged.liczba(), paged.razem(),
                new Summary(totals.liczba(), Money.round(totals.km()), Money.round(totals.kwota())));
    }

    /** [from, to) bounds for the {@code okres} parameter; unknown value → 400. */
    String[] range(String period) {
        LocalDate firstOfMonth = LocalDate.now(clock).withDayOfMonth(1);
        return switch (period) {
            case "ten_miesiac" -> new String[] {at(firstOfMonth), at(firstOfMonth.plusMonths(1))};
            case "poprzedni_miesiac" -> new String[] {at(firstOfMonth.minusMonths(1)), at(firstOfMonth)};
            case "wszystkie" -> new String[] {EPOCH, FOREVER};
            default -> throw ApiException.walidacja("Nieprawidłowy parametr „okres”.",
                    Map.of("okres", "Dozwolone wartości: ten_miesiac, poprzedni_miesiac, wszystkie."));
        };
    }

    private static String at(LocalDate date) {
        return ISO.format(date.atStartOfDay());
    }

    private static Long seconds(String start, String end) {
        if (start == null || end == null) return null;
        try {
            return Math.max(0, Duration.between(LocalDateTime.parse(start), LocalDateTime.parse(end)).toSeconds());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
