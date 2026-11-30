package pk.wieik.scootify.api;

import pk.wieik.scootify.repository.UserRepository.UserAccount;

/** The {@code User} JSON object of docs/api.md. Never carries the password hash. */
public record UserDto(int id, String login, String imieNazwisko, String email, String telefon, String rola,
                      double saldo, boolean zablokowany, String utworzono) {
    public static UserDto from(UserAccount a) {
        return new UserDto(a.id(), a.login(), a.imieNazwisko(), a.email(), a.telefon(),
                CurrentUser.rolaFor(a.uprawnienia()), a.saldo(), a.zablokowany(), a.utworzono());
    }
}
