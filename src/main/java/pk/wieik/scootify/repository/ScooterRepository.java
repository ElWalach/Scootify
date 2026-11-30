package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.model.Timestamps;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ScooterRepository {
    public record ScooterRow(int id, String kodQr, String model, int maxPredkosc,
                             String strefa, int bateria, String status,
                             double szerokosc, double dlugosc) {}

    public List<ScooterRow> findAll() throws SQLException {
        String sql = """
            SELECT h.id, h.kod_qr,
                   m.producent || ' ' || m.nazwa AS model,
                   m.max_predkosc,
                   s.nazwa AS strefa,
                   h.bateria, h.status, h.szerokosc, h.dlugosc
            FROM hulajnogi h
            JOIN modele m ON m.id = h.model_id
            JOIN strefy s ON s.id = h.strefa_id
            ORDER BY h.id
            LIMIT 200
            """;
        List<ScooterRow> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new ScooterRow(
                        rs.getInt("id"), rs.getString("kod_qr"), rs.getString("model"),
                        rs.getInt("max_predkosc"), rs.getString("strefa"),
                        rs.getInt("bateria"), rs.getString("status"),
                        rs.getDouble("szerokosc"), rs.getDouble("dlugosc")));
            }
        }
        return rows;
    }

    // ---- REST catalog (GET /api/scooters) ---------------------------------------------------------------------

    /** Who is asking: {@code everything} for service/admin; otherwise reservations by others are hidden. */
    public record Visibility(boolean everything, Integer userId) {
        public static final Visibility PUBLIC = new Visibility(false, null);
        public static final Visibility EVERYTHING = new Visibility(true, null);

        public static Visibility ofUser(int userId) {
            return new Visibility(false, userId);
        }
    }

    public record CatalogRow(int id, String kodQr, String status, int bateria, double szerokosc, double dlugosc,
                             String numerSeryjny, String dataZakupu, boolean online,
                             int modelId, String producent, String modelNazwa, int maxPredkosc, int zasiegKm,
                             int strefaId, String strefaNazwa, String strefaTyp, Integer odleglosc) {
        CatalogRow withOdleglosc(int meters) {
            return new CatalogRow(id, kodQr, status, bateria, szerokosc, dlugosc, numerSeryjny, dataZakupu, online,
                    modelId, producent, modelNazwa, maxPredkosc, zasiegKm, strefaId, strefaNazwa, strefaTyp, meters);
        }
    }

    public record SearchResult(List<CatalogRow> rows, long total) {}

    /** An expired reservation counts as free, so it is reported (and filtered) as {@code dostepna}. Takes 1 param. */
    private static final String EFFECTIVE_STATUS = "CASE WHEN h.status = 'zarezerwowana' "
            + "AND h.zarezerwowana_do < ? THEN 'dostepna' ELSE h.status END";

    private static final String CATALOG_SELECT = """
            SELECT h.id, h.kod_qr, CASE WHEN h.status = 'zarezerwowana' AND h.zarezerwowana_do < ?
                       THEN 'dostepna' ELSE h.status END AS status, h.bateria, h.szerokosc, h.dlugosc, h.numer_seryjny, h.data_zakupu,
                   h.online, m.id AS model_id, m.producent, m.nazwa AS model_nazwa, m.max_predkosc, m.zasieg_km,
                   s.id AS strefa_id, s.nazwa AS strefa_nazwa, s.typ AS strefa_typ
            """;
    private static final String CATALOG_FROM = """
            FROM hulajnogi h
            JOIN modele m ON m.id = h.model_id
            JOIN strefy s ON s.id = h.strefa_id
            """;

    public Optional<CatalogRow> findById(int id, Visibility visibility) throws SQLException {
        List<Object> params = new ArrayList<>();
        List<String> where = new ArrayList<>();
        String now = Timestamps.nowText();
        where.add("h.id = ?");
        params.add(id);
        addVisibility(where, params, visibility, now);
        try (Connection connection = Database.getConnection()) {
            List<CatalogRow> rows = select(connection, " WHERE " + String.join(" AND ", where), params, now);
            return rows.stream().findFirst();
        }
    }

    /**
     * Filtered, sorted, paged search. Without a reference point everything (incl. paging) happens in SQL. With one,
     * SQL only applies a bounding-box pre-filter; exact haversine filtering, {@code odleglosc}, distance sorting and
     * paging then happen in Java.
     */
    public SearchResult search(ScooterQuery q, Visibility visibility) throws SQLException {
        return search(q, visibility, null);
    }

    /** Admin catalog: every status; {@code text} (optional) matches a substring of the code or the serial number. */
    public SearchResult searchAdmin(ScooterQuery q, String text) throws SQLException {
        return search(q, Visibility.EVERYTHING, text);
    }

    private SearchResult search(ScooterQuery q, Visibility visibility, String text) throws SQLException {
        List<Object> params = new ArrayList<>();
        List<String> where = new ArrayList<>();
        String now = Timestamps.nowText();
        addFilters(q, where, params, now);
        addVisibility(where, params, visibility, now);
        if (text != null && !text.isEmpty()) {
            where.add("(h.kod_qr LIKE ? ESCAPE '\\' OR h.numer_seryjny LIKE ? ESCAPE '\\')");
            params.add("%" + escapeLike(text) + "%");
            params.add("%" + escapeLike(text) + "%");
        }
        String whereSql = where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where);

        try (Connection connection = Database.getConnection()) {
            if (q.hasPoint()) return searchAround(connection, q, whereSql, params, now);

            long total;
            try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) " + CATALOG_FROM + whereSql)) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    total = rs.next() ? rs.getLong(1) : 0;
                }
            }
            List<Object> pageParams = new ArrayList<>(params);
            pageParams.add(q.liczba());
            pageParams.add(q.offset());
            List<CatalogRow> rows = select(connection, whereSql + orderBy(q.sort()) + " LIMIT ? OFFSET ?", pageParams, now);
            return new SearchResult(rows, total);
        }
    }

    private SearchResult searchAround(Connection connection, ScooterQuery q, String whereSql, List<Object> params,
                                      String now) throws SQLException {
        List<CatalogRow> candidates = select(connection, whereSql + orderBy(q.sort()), params, now);
        List<CatalogRow> hits = new ArrayList<>();
        for (CatalogRow row : candidates) {
            int meters = (int) Math.round(Geo.haversineMeters(q.lat(), q.lng(), row.szerokosc(), row.dlugosc()));
            if (q.promien() == null || meters <= q.promien()) hits.add(row.withOdleglosc(meters));
        }
        if (q.sort() == ScooterQuery.Sort.ODLEGLOSC) {
            hits.sort(Comparator.comparingInt(CatalogRow::odleglosc).thenComparingInt(CatalogRow::id));
        }
        int from = (int) Math.min(q.offset(), hits.size());
        int to = (int) Math.min((long) from + q.liczba(), hits.size());
        return new SearchResult(List.copyOf(hits.subList(from, to)), hits.size());
    }

    /** Only whitelisted SQL fragments are appended; every value is a bound parameter. */
    private static void addFilters(ScooterQuery q, List<String> where, List<Object> params, String now) {
        if (!q.statusy().isEmpty()) {
            where.add(EFFECTIVE_STATUS + " IN ("
                    + String.join(", ", java.util.Collections.nCopies(q.statusy().size(), "?")) + ")");
            params.add(now);
            params.addAll(q.statusy());
        }
        if (q.bateriaOd() != null) {
            where.add("h.bateria >= ?");
            params.add(q.bateriaOd());
        }
        if (q.bateriaDo() != null) {
            where.add("h.bateria <= ?");
            params.add(q.bateriaDo());
        }
        if (q.strefaId() != null) {
            where.add("h.strefa_id = ?");
            params.add(q.strefaId());
        }
        if (q.modelId() != null) {
            where.add("h.model_id = ?");
            params.add(q.modelId());
        }
        if (q.prefiksKodu() != null && !q.prefiksKodu().isEmpty()) {
            where.add("h.kod_qr LIKE ? ESCAPE '\\'"); // SQLite LIKE is case-insensitive for ASCII
            params.add(escapeLike(q.prefiksKodu()) + "%");
        }
        if (q.hasBox()) addBox(where, params, q.minLat(), q.maxLat(), q.minLng(), q.maxLng());
        if (q.hasPoint() && q.promien() != null) {
            Geo.Box box = Geo.boundingBox(q.lat(), q.lng(), q.promien());
            addBox(where, params, box.minLat(), box.maxLat(), box.minLng(), box.maxLng());
        }
    }

    private static void addBox(List<String> where, List<Object> params,
                               double minLat, double maxLat, double minLng, double maxLng) {
        where.add("h.szerokosc BETWEEN ? AND ?");
        params.add(minLat);
        params.add(maxLat);
        where.add("h.dlugosc BETWEEN ? AND ?");
        params.add(minLng);
        params.add(maxLng);
    }

    /** Reservations by others are hidden – unless they have expired, which makes the scooter free again. */
    private static void addVisibility(List<String> where, List<Object> params, Visibility visibility, String now) {
        if (visibility.everything()) return;
        if (visibility.userId() == null) {
            where.add("(h.status <> 'zarezerwowana' OR h.zarezerwowana_do < ?)");
            params.add(now);
        } else {
            where.add("(h.status <> 'zarezerwowana' OR h.zarezerwowana_przez = ? OR h.zarezerwowana_do < ?)");
            params.add(visibility.userId());
            params.add(now);
        }
    }

    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String orderBy(ScooterQuery.Sort sort) {
        return switch (sort) {
            case BATERIA -> " ORDER BY h.bateria, h.id";
            case BATERIA_MALEJACO -> " ORDER BY h.bateria DESC, h.id";
            case KOD_QR -> " ORDER BY h.kod_qr COLLATE NOCASE, h.id";
            case ID, ODLEGLOSC -> " ORDER BY h.id"; // ODLEGLOSC is sorted in Java
        };
    }

    private static List<CatalogRow> select(Connection connection, String tail, List<Object> params, String now)
            throws SQLException {
        List<CatalogRow> rows = new ArrayList<>();
        List<Object> all = new ArrayList<>();
        all.add(now); // the placeholder in CATALOG_SELECT comes first
        all.addAll(params);
        try (PreparedStatement ps = connection.prepareStatement(CATALOG_SELECT + CATALOG_FROM + tail)) {
            bind(ps, all);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new CatalogRow(rs.getInt("id"), rs.getString("kod_qr"), rs.getString("status"),
                            rs.getInt("bateria"), rs.getDouble("szerokosc"), rs.getDouble("dlugosc"),
                            rs.getString("numer_seryjny"), rs.getString("data_zakupu"), rs.getInt("online") == 1,
                            rs.getInt("model_id"), rs.getString("producent"), rs.getString("model_nazwa"),
                            rs.getInt("max_predkosc"), rs.getInt("zasieg_km"),
                            rs.getInt("strefa_id"), rs.getString("strefa_nazwa"), rs.getString("strefa_typ"), null));
                }
            }
        }
        return rows;
    }

    // ---- admin fleet (api/admin/scooters) ----------------------------------------------------------------------

    public record ModelRow(int id, String producent, String nazwa, int maxPredkosc, int zasiegKm) {}

    public record ZoneLookupRow(int id, String nazwa, String typ) {}

    /** Admin-only list columns that the shared catalog query does not carry. */
    public record AdminExtras(String ostatniPrzejazd, int otwarteZgloszenia) {}

    /** Values of the admin create/update form, already validated. */
    public record AdminData(String kodQr, int modelId, String numerSeryjny, String dataZakupu, int strefaId,
                            int bateria, double szerokosc, double dlugosc, String status) {
        public AdminData withCode(String code) {
            return new AdminData(code, modelId, numerSeryjny, dataZakupu, strefaId, bateria, szerokosc, dlugosc,
                    status);
        }
    }

    public record HistoryRow(int id, String zStatusu, String naStatus, Integer zmienilId, String zmienilLogin,
                             String notatka, String zmieniono) {}

    public record HistoryPage(List<HistoryRow> rows, long total) {}

    public List<ModelRow> findModels() throws SQLException {
        String sql = "SELECT id, producent, nazwa, max_predkosc, zasieg_km FROM modele ORDER BY producent, nazwa, id";
        List<ModelRow> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new ModelRow(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4), rs.getInt(5)));
            }
        }
        return rows;
    }

    public List<ZoneLookupRow> findZoneLookups() throws SQLException {
        List<ZoneLookupRow> rows = new ArrayList<>();
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT id, nazwa, typ FROM strefy ORDER BY nazwa, id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) rows.add(new ZoneLookupRow(rs.getInt(1), rs.getString(2), rs.getString(3)));
        }
        return rows;
    }

    /** Last ride start (cancelled rides ignored) and number of unresolved fault reports per scooter id. */
    public Map<Integer, AdminExtras> findAdminExtras(Collection<Integer> ids) throws SQLException {
        Map<Integer, AdminExtras> result = new HashMap<>();
        if (ids.isEmpty()) return result;
        String in = " IN (" + String.join(", ", java.util.Collections.nCopies(ids.size(), "?")) + ")";
        Map<Integer, String> last = new HashMap<>();
        Map<Integer, Integer> open = new HashMap<>();
        try (Connection c = Database.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("SELECT hulajnoga_id, MAX(rozpoczecie) FROM przejazdy "
                    + "WHERE status <> 'anulowany' AND hulajnoga_id" + in + " GROUP BY hulajnoga_id")) {
                bind(ps, new ArrayList<>(ids));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) last.put(rs.getInt(1), rs.getString(2));
                }
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT hulajnoga_id, COUNT(*) FROM zgloszenia "
                    + "WHERE status <> 'rozwiazane' AND hulajnoga_id" + in + " GROUP BY hulajnoga_id")) {
                bind(ps, new ArrayList<>(ids));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) open.put(rs.getInt(1), rs.getInt(2));
                }
            }
        }
        for (Integer id : ids) result.put(id, new AdminExtras(last.get(id), open.getOrDefault(id, 0)));
        return result;
    }

    public boolean modelExists(Connection c, int id) throws SQLException {
        return exists(c, "SELECT 1 FROM modele WHERE id = ?", id);
    }

    public boolean zoneExists(Connection c, int id) throws SQLException {
        return exists(c, "SELECT 1 FROM strefy WHERE id = ?", id);
    }

    /** Is the code (case-insensitive) used by a scooter other than {@code exceptId} (0 = none)? */
    public boolean codeTaken(Connection c, String code, int exceptId) throws SQLException {
        return exists(c, "SELECT 1 FROM hulajnogi WHERE kod_qr = ? COLLATE NOCASE AND id <> ?", code, exceptId);
    }

    public boolean serialTaken(Connection c, String serial, int exceptId) throws SQLException {
        return exists(c, "SELECT 1 FROM hulajnogi WHERE numer_seryjny = ? COLLATE NOCASE AND id <> ?", serial,
                exceptId);
    }

    /** Next {@code SC-NNNN}: one above the highest numeric suffix of any {@code SC-<digits>} code. */
    public String nextCode(Connection c) throws SQLException {
        String sql = "SELECT MAX(CAST(SUBSTR(kod_qr, 4) AS INTEGER)) FROM hulajnogi "
                + "WHERE kod_qr GLOB 'SC-[0-9]*' AND kod_qr NOT GLOB 'SC-*[^0-9]*'";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            int max = rs.next() ? rs.getInt(1) : 0;
            return String.format("SC-%04d", max + 1);
        }
    }

    public int insert(Connection c, AdminData d, String now) throws SQLException {
        String sql = "INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc, "
                + "numer_seryjny, data_zakupu, aktualizacja) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, d.kodQr());
            ps.setInt(2, d.modelId());
            ps.setInt(3, d.strefaId());
            ps.setInt(4, d.bateria());
            ps.setString(5, d.status());
            ps.setDouble(6, d.szerokosc());
            ps.setDouble(7, d.dlugosc());
            ps.setString(8, d.numerSeryjny());
            ps.setString(9, d.dataZakupu());
            ps.setString(10, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    /** Full update of the form fields; the status is never touched here (see {@link #changeStatus}). */
    public boolean update(Connection c, int id, AdminData d, String now) throws SQLException {
        String sql = "UPDATE hulajnogi SET kod_qr = ?, model_id = ?, strefa_id = ?, bateria = ?, szerokosc = ?, "
                + "dlugosc = ?, numer_seryjny = ?, data_zakupu = ?, aktualizacja = ? WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, d.kodQr());
            ps.setInt(2, d.modelId());
            ps.setInt(3, d.strefaId());
            ps.setInt(4, d.bateria());
            ps.setDouble(5, d.szerokosc());
            ps.setDouble(6, d.dlugosc());
            ps.setString(7, d.numerSeryjny());
            ps.setString(8, d.dataZakupu());
            ps.setString(9, now);
            ps.setInt(10, id);
            return ps.executeUpdate() == 1;
        }
    }

    /** Conditional on the status read earlier, so a concurrent change makes it return {@code false}. */
    public boolean changeStatus(Connection c, int id, String from, String to, String now) throws SQLException {
        String sql = "UPDATE hulajnogi SET status = ?, zarezerwowana_przez = NULL, zarezerwowana_do = NULL, "
                + "aktualizacja = ? WHERE id = ? AND status = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, to);
            ps.setString(2, now);
            ps.setInt(3, id);
            ps.setString(4, from);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean hasActiveRide(Connection c, int scooterId) throws SQLException {
        return exists(c, "SELECT 1 FROM przejazdy WHERE hulajnoga_id = ? AND status IN ('aktywny', 'wstrzymany')",
                scooterId);
    }

    public boolean hasRides(Connection c, int scooterId) throws SQLException {
        return exists(c, "SELECT 1 FROM przejazdy WHERE hulajnoga_id = ?", scooterId);
    }

    /** {@code historia_statusow.encja_id} has no FK, so the rows must go with the scooter (ids can be reused). */
    public void deleteHistory(Connection c, int scooterId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "DELETE FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ?")) {
            ps.setInt(1, scooterId);
            ps.executeUpdate();
        }
    }

    public boolean delete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM hulajnogi WHERE id = ?")) {
            ps.setInt(1, id);
            return ps.executeUpdate() == 1;
        }
    }

    public boolean exists(int id) throws SQLException {
        try (Connection c = Database.getConnection()) {
            return exists(c, "SELECT 1 FROM hulajnogi WHERE id = ?", id);
        }
    }

    /** Status history of a scooter, newest first. */
    public HistoryPage findHistory(int scooterId, long offset, int limit) throws SQLException {
        String from = "FROM historia_statusow h LEFT JOIN uzytkownicy u ON u.id = h.zmienil_id "
                + "WHERE h.encja = 'hulajnoga' AND h.encja_id = ?";
        String sql = "SELECT h.id, h.z_statusu, h.na_status, h.zmienil_id, u.login, h.notatka, h.zmieniono " + from
                + " ORDER BY h.zmieniono DESC, h.id DESC LIMIT ? OFFSET ?";
        List<HistoryRow> rows = new ArrayList<>();
        long total = 0;
        try (Connection c = Database.getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) " + from)) {
                ps.setInt(1, scooterId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) total = rs.getLong(1);
                }
            }
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, scooterId);
                ps.setInt(2, limit);
                ps.setLong(3, offset);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int by = rs.getInt(4);
                        Integer byId = rs.wasNull() ? null : by;
                        rows.add(new HistoryRow(rs.getInt(1), rs.getString(2), rs.getString(3), byId,
                                rs.getString(5), rs.getString(6), rs.getString(7)));
                    }
                }
            }
        }
        return new HistoryPage(rows, total);
    }

    private static boolean exists(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, List.of(params));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
    }
}
