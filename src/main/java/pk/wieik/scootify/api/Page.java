package pk.wieik.scootify.api;

import java.util.List;

/** Paged response: {@code {"elementy": [...], "strona": 1, "liczba": 20, "razem": 57}}. */
public record Page<T>(List<T> elementy, int strona, int liczba, long razem) {
    public static <T> Page<T> of(List<T> elementy, PageRequest request, long razem) {
        return new Page<>(elementy, request.strona(), request.liczba(), razem);
    }
}
