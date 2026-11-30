package pk.wieik.scootify.service;

import java.util.Map;
import java.util.Set;

/**
 * Pure scooter status state machine (spec table). Says which status changes are allowed at all; extra rules that
 * depend on data (an admin cannot put a scooter {@code w_uzyciu} without a ride) live in the callers.
 */
public final class StatusTransitions {
    public static final String DOSTEPNA = "dostepna";
    public static final String ZAREZERWOWANA = "zarezerwowana";
    public static final String W_UZYCIU = "w_uzyciu";
    public static final String DO_NALADOWANIA = "do_naladowania";
    public static final String W_SERWISIE = "w_serwisie";

    private static final Map<String, Set<String>> ALLOWED = Map.of(
            DOSTEPNA, Set.of(ZAREZERWOWANA, W_UZYCIU, DO_NALADOWANIA, W_SERWISIE),
            W_UZYCIU, Set.of(DOSTEPNA, DO_NALADOWANIA),
            DO_NALADOWANIA, Set.of(DOSTEPNA, W_SERWISIE),
            W_SERWISIE, Set.of(DOSTEPNA, DO_NALADOWANIA),
            ZAREZERWOWANA, Set.of(DOSTEPNA, W_UZYCIU));

    private StatusTransitions() {}

    public static Set<String> all() {
        return ALLOWED.keySet();
    }

    public static boolean isStatus(String status) {
        return status != null && ALLOWED.containsKey(status);
    }

    /** All statuses reachable from {@code from} in one step; empty for an unknown status. */
    public static Set<String> allowedFrom(String from) {
        return from == null ? Set.of() : ALLOWED.getOrDefault(from, Set.of());
    }

    /** {@code false} for unknown statuses and for "changing" to the same status. */
    public static boolean isAllowed(String from, String to) {
        return to != null && allowedFrom(from).contains(to);
    }
}
