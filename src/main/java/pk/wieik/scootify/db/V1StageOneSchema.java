package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Migration 1: the stage-1 schema, exactly as the old {@code Database.initialize()} created it. Everything is
 * {@code IF NOT EXISTS}, so an existing stage-1 database is simply recorded as version 1.
 */
final class V1StageOneSchema implements Migration {
    @Override
    public int version() {
        return 1;
    }

    @Override
    public String description() {
        return "Stage-1 schema (uzytkownicy, modele, strefy, hulajnogi, przejazdy)";
    }

    @Override
    public void apply(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            // uprawnienia: 0 - klient, 1 - serwisant, 2 - administrator
            statement.execute("""
                CREATE TABLE IF NOT EXISTS uzytkownicy (
                    id INTEGER PRIMARY KEY,
                    login TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    haslo TEXT NOT NULL,
                    uprawnienia INTEGER NOT NULL DEFAULT 0
                        CHECK (uprawnienia IN (0, 1, 2)),
                    saldo REAL NOT NULL DEFAULT 0,
                    zablokowany INTEGER NOT NULL DEFAULT 0
                        CHECK (zablokowany IN (0, 1))
                )
                """);

            statement.execute("""
                CREATE TABLE IF NOT EXISTS modele (
                    id INTEGER PRIMARY KEY,
                    producent TEXT NOT NULL,
                    nazwa TEXT NOT NULL,
                    max_predkosc INTEGER NOT NULL CHECK (max_predkosc > 0),
                    zasieg_km INTEGER NOT NULL CHECK (zasieg_km > 0),
                    UNIQUE (producent, nazwa)
                )
                """);

            statement.execute("""
                CREATE TABLE IF NOT EXISTS strefy (
                    id INTEGER PRIMARY KEY,
                    nazwa TEXT NOT NULL UNIQUE
                )
                """);

            statement.execute("""
                CREATE TABLE IF NOT EXISTS hulajnogi (
                    id INTEGER PRIMARY KEY,
                    kod_qr TEXT NOT NULL UNIQUE,
                    model_id INTEGER NOT NULL,
                    strefa_id INTEGER NOT NULL,
                    bateria INTEGER NOT NULL CHECK (bateria BETWEEN 0 AND 100),
                    status TEXT NOT NULL DEFAULT 'dostepna'
                        CHECK (status IN ('dostepna', 'w_uzyciu', 'w_serwisie', 'do_naladowania')),
                    szerokosc REAL NOT NULL,
                    dlugosc REAL NOT NULL,
                    FOREIGN KEY (model_id) REFERENCES modele(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT,
                    FOREIGN KEY (strefa_id) REFERENCES strefy(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT
                )
                """);

            statement.execute("""
                CREATE TABLE IF NOT EXISTS przejazdy (
                    id INTEGER PRIMARY KEY,
                    uzytkownik_id INTEGER NOT NULL,
                    hulajnoga_id INTEGER NOT NULL,
                    rozpoczecie TEXT NOT NULL,
                    zakonczenie TEXT,
                    koszt REAL NOT NULL DEFAULT 0 CHECK (koszt >= 0),
                    FOREIGN KEY (uzytkownik_id) REFERENCES uzytkownicy(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT,
                    FOREIGN KEY (hulajnoga_id) REFERENCES hulajnogi(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT
                )
                """);

            statement.execute("CREATE INDEX IF NOT EXISTS idx_hulajnogi_model ON hulajnogi(model_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_hulajnogi_strefa ON hulajnogi(strefa_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_przejazdy_uzytkownik ON przejazdy(uzytkownik_id)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_przejazdy_hulajnoga ON przejazdy(hulajnoga_id)");
        }
    }
}
