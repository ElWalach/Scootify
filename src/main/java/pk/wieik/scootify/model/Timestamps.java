package pk.wieik.scootify.model;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/** Local (Europe/Warsaw) timestamps as stored in TEXT columns: {@code yyyy-MM-dd'T'HH:mm:ss}, sortable as text. */
public final class Timestamps {
    public static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private Timestamps() {}

    public static LocalDateTime now() {
        return LocalDateTime.now(ZONE).truncatedTo(ChronoUnit.SECONDS);
    }

    public static String format(LocalDateTime time) {
        return time.format(FORMAT);
    }

    public static String nowText() {
        return format(now());
    }

    public static LocalDateTime parse(String text) {
        return LocalDateTime.parse(text, FORMAT);
    }
}
