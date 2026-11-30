package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Validation rules for the public contact form. */
public final class ContactValidator {
    public static final int NAME_MAX = 80;
    public static final int EMAIL_MAX = 120;
    public static final int MESSAGE_MIN = 10;
    public static final int MESSAGE_MAX = 2000;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s.]+$");

    /** Trimmed, validated form values. */
    public record Contact(String imie, String email, String wiadomosc) {}

    private ContactValidator() {}

    /** Returns the trimmed values or throws 400 WALIDACJA listing every invalid field in {@code pola}. */
    public static Contact validate(String imie, String email, String wiadomosc) {
        String name = imie == null ? "" : imie.trim();
        String mail = email == null ? "" : email.trim();
        String message = wiadomosc == null ? "" : wiadomosc.trim();

        Map<String, String> pola = new LinkedHashMap<>();
        if (name.isEmpty() || name.length() > NAME_MAX) {
            pola.put("imie", "Imię musi mieć od 1 do " + NAME_MAX + " znaków.");
        }
        if (mail.isEmpty() || mail.length() > EMAIL_MAX || !EMAIL.matcher(mail).matches()) {
            pola.put("email", "Podaj poprawny adres e-mail (maks. " + EMAIL_MAX + " znaków).");
        }
        if (message.length() < MESSAGE_MIN || message.length() > MESSAGE_MAX) {
            pola.put("wiadomosc", "Wiadomość musi mieć od " + MESSAGE_MIN + " do " + MESSAGE_MAX + " znaków.");
        }
        if (!pola.isEmpty()) {
            throw ApiException.walidacja("Formularz zawiera błędy.", pola);
        }
        return new Contact(name, mail, message);
    }
}
