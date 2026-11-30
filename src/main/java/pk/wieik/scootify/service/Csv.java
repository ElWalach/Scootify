package pk.wieik.scootify.service;

import java.util.List;

/** Minimal Excel-PL friendly CSV: {@code ;} separator, CRLF line ends, RFC-4180 quoting, formula-injection guard. */
public final class Csv {
    public static final char SEPARATOR = ';';
    public static final String EOL = "\r\n";

    private Csv() {}

    /** Neutralises spreadsheet formulas: values starting with {@code = + - @}, tab or CR get a leading {@code '}. */
    public static String guard(String value) {
        if (value == null || value.isEmpty()) return "";
        return switch (value.charAt(0)) {
            case '=', '+', '-', '@', '\t', '\r' -> "'" + value;
            default -> value;
        };
    }

    /** Guards the value, then quotes it when it contains the separator, a quote or a line break. */
    public static String cell(String value) {
        String safe = guard(value);
        boolean quote = safe.indexOf(SEPARATOR) >= 0 || safe.indexOf('"') >= 0
                || safe.indexOf('\n') >= 0 || safe.indexOf('\r') >= 0;
        return quote ? '"' + safe.replace("\"", "\"\"") + '"' : safe;
    }

    /** One record including the trailing CRLF. */
    public static String line(List<String> cells) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(SEPARATOR);
            sb.append(cell(cells.get(i)));
        }
        return sb.append(EOL).toString();
    }
}
