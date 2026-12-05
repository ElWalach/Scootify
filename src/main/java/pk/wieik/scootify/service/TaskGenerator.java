package pk.wieik.scootify.service;

import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.ServiceTaskRepository;
import pk.wieik.scootify.repository.ServiceTaskRepository.NewTask;
import pk.wieik.scootify.repository.ServiceTaskRepository.OpenReport;
import pk.wieik.scootify.repository.ServiceTaskRepository.ScooterRef;
import pk.wieik.scootify.repository.ServiceTaskRepository.ZoneShape;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;

/**
 * Creates the automatic service tasks. Every rule is idempotent: it only adds a task where none is open yet, so
 * running it again changes nothing. Rules:
 * <ul>
 *   <li>battery below 20 % and no open {@code bateria} task → one, priority {@code wysoki} below 10 %, else
 *       {@code sredni};</li>
 *   <li>unresolved report without any {@code naprawa} task → one, with the report's priority and assignee;</li>
 *   <li>{@code dostepna} / {@code do_naladowania} scooter outside every {@code obszar} and {@code parkowanie} zone
 *       and without an open {@code poza_strefa} task → one, priority {@code sredni}.</li>
 * </ul>
 * Runs at application start, after a ride ends and a report is created, and on every read of the task list.
 */
public class TaskGenerator {
    /** Batteries below this level (%) get a charging task. */
    public static final int LOW_BATTERY = 20;
    /** Batteries below this level (%) get the higher priority. */
    static final int CRITICAL_BATTERY = 10;
    static final Set<String> IN_ZONE_TYPES = Set.of("obszar", "parkowanie");

    private final ServiceTaskRepository tasks;

    public TaskGenerator() {
        this(new ServiceTaskRepository());
    }

    TaskGenerator(ServiceTaskRepository tasks) {
        this.tasks = tasks;
    }

    /** Applies all rules in one transaction. */
    public void generate() throws SQLException {
        Tx.run((Tx.VoidWork) c -> generate(c, Timestamps.nowText()));
    }

    /** Applies all rules on the caller's connection (the caller's transaction). */
    public void generate(Connection c, String now) throws SQLException {
        for (ServiceTaskRepository.LowBattery scooter : tasks.lowBattery(c, LOW_BATTERY)) {
            openBatteryTaskIfLow(c, scooter.id(), scooter.bateria(), lowBatteryNote(scooter.bateria()), now);
        }

        for (OpenReport report : tasks.openReportsWithoutRepairTask(c)) {
            create(c, new NewTask("naprawa", report.hulajnogaId(), report.id(), report.przypisanyId(),
                    report.priorytet(), repairNote(report)), now);
        }

        List<List<double[]>> areas = tasks.zones(c).stream()
                .filter(z -> IN_ZONE_TYPES.contains(z.typ()))
                .map(ZoneShape::wielokat)
                .filter(polygon -> polygon.size() >= 3)
                .toList();
        for (ScooterRef scooter : tasks.zoneCheckCandidates(c)) {
            if (outsideAll(scooter.szerokosc(), scooter.dlugosc(), areas)) {
                create(c, new NewTask("poza_strefa", scooter.id(), null, null, "sredni",
                        "Hulajnoga poza strefami obszaru i parkowania."), now);
            }
        }
    }

    /**
     * Opens a {@code bateria} task for the scooter when its battery is below {@link #LOW_BATTERY} and no such task is
     * open. Used by the ride end, which passes its own note. True when a task was created.
     */
    public boolean openBatteryTaskIfLow(Connection c, int scooterId, int battery, String note, String now)
            throws SQLException {
        if (battery >= LOW_BATTERY || tasks.hasOpenTask(c, scooterId, "bateria")) return false;
        create(c, new NewTask("bateria", scooterId, null, null, batteryPriority(battery), note), now);
        return true;
    }

    /** {@code wysoki} below {@link #CRITICAL_BATTERY} percent, otherwise {@code sredni}. */
    static String batteryPriority(int battery) {
        return battery < CRITICAL_BATTERY ? "wysoki" : "sredni";
    }

    /** True when the point lies in none of the polygons (vertices as {@code [lat, lng]}). */
    static boolean outsideAll(double lat, double lng, List<List<double[]>> polygons) {
        return polygons.stream().noneMatch(polygon -> Geo.pointInPolygon(lat, lng, polygon));
    }

    static String lowBatteryNote(int battery) {
        return "Niski poziom baterii (" + battery + "%)";
    }

    static String repairNote(OpenReport report) {
        return report.opis() == null ? report.kategoria() : report.kategoria() + ": " + report.opis();
    }

    /** Inserts the task with its creation history row (from no status to {@code otwarte}). */
    private void create(Connection c, NewTask task, String now) throws SQLException {
        int id = tasks.insertTask(c, task, now);
        tasks.insertHistory(c, "zadanie", id, null, "otwarte", null, task.notatka(), now);
    }
}
