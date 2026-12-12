package pk.wieik.scootify.api;

import java.util.Map;

/** Error that is rendered as the standard envelope {@code {"blad": {"kod", "komunikat", "pola"}}}. */
public class ApiException extends RuntimeException {
    private final int status;
    private final String kod;
    private final Map<String, String> pola;

    public ApiException(int status, String kod, String komunikat, Map<String, String> pola) {
        super(komunikat, null, false, false); // no stack trace: these are expected control flow
        this.status = status;
        this.kod = kod;
        this.pola = pola == null ? Map.of() : Map.copyOf(pola);
    }

    public int status() {
        return status;
    }

    public String kod() {
        return kod;
    }

    public String komunikat() {
        return getMessage();
    }

    public Map<String, String> pola() {
        return pola;
    }

    public static ApiException walidacja(String komunikat) {
        return walidacja(komunikat, Map.of());
    }

    public static ApiException walidacja(String komunikat, Map<String, String> pola) {
        return new ApiException(400, "WALIDACJA", komunikat, pola);
    }

    public static ApiException niezalogowany() {
        return new ApiException(401, "NIEZALOGOWANY", "Zaloguj się, aby kontynuować.", Map.of());
    }

    public static ApiException nieprawidlowyToken() {
        return new ApiException(401, "NIEPRAWIDLOWY_TOKEN", "Token jest niepoprawny lub wygasł.", Map.of());
    }

    public static ApiException brakUprawnien() {
        return brakUprawnien("Brak uprawnień do wykonania tej operacji.");
    }

    public static ApiException brakUprawnien(String komunikat) {
        return new ApiException(403, "BRAK_UPRAWNIEN", komunikat, Map.of());
    }

    public static ApiException nieZnaleziono(String komunikat) {
        return new ApiException(404, "NIE_ZNALEZIONO", komunikat, Map.of());
    }

    public static ApiException metodaNiedozwolona() {
        return new ApiException(405, "METODA_NIEDOZWOLONA", "Metoda HTTP nie jest obsługiwana dla tego adresu.",
                Map.of());
    }

    public static ApiException konflikt(String komunikat) {
        return new ApiException(409, "KONFLIKT", komunikat, Map.of());
    }

    /** 422: the vehicle is not where the operation needs it to be (e.g. outside the target zone). */
    public static ApiException pozaStrefa(String komunikat) {
        return new ApiException(422, "POZA_STREFA", komunikat, Map.of());
    }

    public static ApiException zaDuzoZapytan(String komunikat) {
        return new ApiException(429, "ZA_DUZO_ZAPYTAN", komunikat, Map.of());
    }

    public static ApiException nieprawidloweDane() {
        return new ApiException(401, "NIEPRAWIDLOWE_DANE", "Nieprawidłowy login lub hasło.", Map.of());
    }

    public static ApiException kontoZablokowane() {
        return new ApiException(403, "KONTO_ZABLOKOWANE", "Twoje konto jest zablokowane. Skontaktuj się z nami.",
                Map.of());
    }

    public static ApiException konflikt(String komunikat, Map<String, String> pola) {
        return new ApiException(409, "KONFLIKT", komunikat, pola);
    }

    public static ApiException nieobslugiwanyTyp() {
        return new ApiException(415, "NIEOBSLUGIWANY_TYP", "Oczekiwano nagłówka Content-Type: application/json.",
                Map.of());
    }

    public static ApiException zaDuzeZadanie() {
        return new ApiException(413, "ZA_DUZE_ZADANIE", "Treść żądania jest zbyt duża.", Map.of());
    }

    public static ApiException bladSerwera() {
        return new ApiException(500, "BLAD_SERWERA", "Wystąpił nieoczekiwany błąd serwera.", Map.of());
    }
}
