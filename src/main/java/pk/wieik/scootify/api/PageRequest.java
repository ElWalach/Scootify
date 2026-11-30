package pk.wieik.scootify.api;

import jakarta.servlet.http.HttpServletRequest;

import java.util.LinkedHashMap;
import java.util.Map;

/** Pagination query parameters: {@code strona} (≥ 1, default 1) and {@code liczba} (1..100, default 20). */
public record PageRequest(int strona, int liczba) {
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    public static PageRequest from(HttpServletRequest req) {
        return parse(req.getParameter("strona"), req.getParameter("liczba"));
    }

    static PageRequest parse(String strona, String liczba) {
        Map<String, String> errors = new LinkedHashMap<>();
        int page = 1;
        int size = DEFAULT_SIZE;
        try {
            page = ApiServlet.parseInt("strona", strona, 1, Integer.MAX_VALUE, 1);
        } catch (ApiException e) {
            errors.putAll(e.pola());
        }
        try {
            size = ApiServlet.parseInt("liczba", liczba, 1, MAX_SIZE, DEFAULT_SIZE);
        } catch (ApiException e) {
            errors.putAll(e.pola());
        }
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe parametry stronicowania.", errors);
        return new PageRequest(page, size);
    }

    /** Row offset for SQL {@code LIMIT liczba OFFSET offset}. */
    public long offset() {
        return (long) (strona - 1) * liczba;
    }
}
