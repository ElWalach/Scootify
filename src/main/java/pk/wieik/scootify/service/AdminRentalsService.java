package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.AdminStatsRepository;
import pk.wieik.scootify.repository.AdminStatsRepository.RentalFilter;
import pk.wieik.scootify.repository.AdminStatsRepository.RentalRow;
import pk.wieik.scootify.repository.AdminStatsRepository.ScooterRef;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Admin rentals table and its CSV export: filter validation, "W-000123" numbers and CSV rows. */
public class AdminRentalsService {
    static final Set<String> STATUSES = Set.of("aktywny", "zakonczony", "nieoplacony", "anulowany");
    static final Set<String> SORTS = Set.of("rozpoczecie", "koszt", "czas");
    static final int MAX_QUERY = 100;
    static final List<String> CSV_HEADER = List.of("Numer", "Klient", "E-mail", "Hulajnoga", "Rozpoczęcie",
            "Czas (s)", "Koszt (PLN)", "Status");

    /** Raw query parameters (strings straight from the request; any may be null). */
    public record Params(String status, String q, String od, String doDnia, String sort) {}

    public record Client(int id, String imieNazwisko, String email) {}

    public record Rental(int id, String numer, Client klient, ScooterRef hulajnoga, String rozpoczecie,
                         long czasSek, double koszt, String status) {}

    private final AdminStatsRepository stats;
    private final Supplier<LocalDateTime> clock;

    public AdminRentalsService() {
        this(new AdminStatsRepository(), Timestamps::now);
    }

    public AdminRentalsService(AdminStatsRepository stats, Supplier<LocalDateTime> clock) {
        this.stats = stats;
        this.clock = clock;
    }

    public Page<Rental> rentals(CurrentUser user, Params params, PageRequest page) throws SQLException {
        requireAdmin(user);
        RentalFilter filter = filter(params);
        long total = stats.countRentals(filter);
        List<Rental> rows = stats.findRentals(filter, Timestamps.format(clock.get()), page.offset(), page.liczba())
                .stream().map(AdminRentalsService::toRental).toList();
        return Page.of(rows, page, total);
    }

    /** CSV document (with BOM) for the same filters, no paging, capped at {@link AdminStatsRepository#CSV_MAX_ROWS}. */
    public String csv(CurrentUser user, Params params) throws SQLException {
        requireAdmin(user);
        RentalFilter filter = filter(params);
        StringBuilder out = new StringBuilder("﻿").append(Csv.line(CSV_HEADER));
        for (RentalRow row : stats.findRentals(filter, Timestamps.format(clock.get()), 0,
                AdminStatsRepository.CSV_MAX_ROWS)) {
            out.append(Csv.line(List.of(numer(row.id()), row.imieNazwisko(), row.email() == null ? "" : row.email(),
                    row.hulajnoga().kodQr(), row.rozpoczecie(), Long.toString(row.czasSek()),
                    String.format(Locale.forLanguageTag("pl-PL"), "%.2f", Money.round(row.koszt())), row.status())));
        }
        return out.toString();
    }

    public LocalDate today() {
        return clock.get().toLocalDate();
    }

    static String numer(int id) {
        return String.format("W-%06d", id);
    }

    private static Rental toRental(RentalRow r) {
        return new Rental(r.id(), numer(r.id()), new Client(r.klientId(), r.imieNazwisko(), r.email()), r.hulajnoga(),
                r.rozpoczecie(), r.czasSek(), Money.round(r.koszt()), r.status());
    }

    private static void requireAdmin(CurrentUser user) {
        if (user == null || !user.isAdministrator()) throw ApiException.brakUprawnien();
    }

    static RentalFilter filter(Params p) {
        Map<String, String> errors = new LinkedHashMap<>();
        String status = blankToNull(p.status());
        if (status != null && !STATUSES.contains(status)) {
            errors.put("status", "Dozwolone wartości: aktywny, zakonczony, nieoplacony, anulowany.");
        }
        String q = blankToNull(p.q());
        if (q != null && q.length() > MAX_QUERY) errors.put("q", "Fraza może mieć co najwyżej " + MAX_QUERY + " znaków.");

        LocalDate from = date("od", p.od(), errors);
        LocalDate to = date("do", p.doDnia(), errors);
        if (from != null && to != null && from.isAfter(to)) errors.put("od", "Data początkowa jest późniejsza niż końcowa.");

        String sortRaw = blankToNull(p.sort());
        String sort = "rozpoczecie";
        boolean descending = true; // default: newest first
        if (sortRaw != null) {
            boolean minus = sortRaw.startsWith("-");
            String key = minus ? sortRaw.substring(1) : sortRaw;
            if (SORTS.contains(key)) {
                sort = key;
                descending = minus;
            } else {
                errors.put("sort", "Dozwolone wartości: rozpoczecie, koszt, czas (z opcjonalnym prefiksem „-”).");
            }
        }
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe parametry filtrowania.", errors);

        return new RentalFilter(status, q,
                from == null ? null : Timestamps.format(from.atStartOfDay()),
                to == null ? null : Timestamps.format(to.plusDays(1).atStartOfDay()), sort, descending);
    }

    private static LocalDate date(String name, String raw, Map<String, String> errors) {
        String value = blankToNull(raw);
        if (value == null) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            errors.put(name, "Oczekiwano daty w formacie RRRR-MM-DD.");
            return null;
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
