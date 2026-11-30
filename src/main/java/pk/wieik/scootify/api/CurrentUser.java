package pk.wieik.scootify.api;

/** Logged-in user as seen by the API; {@code rola} is "klient" | "serwisant" | "administrator". */
public record CurrentUser(int id, String login, String rola) {
    public static final String KLIENT = "klient";
    public static final String SERWISANT = "serwisant";
    public static final String ADMINISTRATOR = "administrator";

    /** Maps {@code uzytkownicy.uprawnienia} (0/1/2) to the JSON role name; null for unknown values. */
    public static String rolaFor(int uprawnienia) {
        return switch (uprawnienia) {
            case 0 -> KLIENT;
            case 1 -> SERWISANT;
            case 2 -> ADMINISTRATOR;
            default -> null;
        };
    }

    public boolean isAdministrator() {
        return ADMINISTRATOR.equals(rola);
    }

    /** Serwisant or administrator. */
    public boolean isService() {
        return SERWISANT.equals(rola) || isAdministrator();
    }
}
