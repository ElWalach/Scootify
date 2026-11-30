package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Migration 2: extends the stage-1 tables with the stage-2 domain columns. {@code hulajnogi} is rebuilt because its
 * status CHECK changes ({@code zarezerwowana}); {@code przejazdy} and the others only gain columns.
 *
 * <p>Stage-1 rides are converted as follows: finished rides ({@code zakonczenie} set) get
 * {@code status = 'zakonczony'} through the column default; rides that never ended (stage-1 "in progress") become
 * {@code 'anulowany'} because they cannot be billed and must not occupy the partial unique indexes. Stage-1 times
 * used {@code yyyy-MM-dd HH:mm}; {@code rozpoczecie} and {@code zakonczenie} are normalised to ISO
 * {@code yyyy-MM-dd'T'HH:mm:ss} (idempotent, NULLs untouched).
 */
final class V2ExtendExistingTables implements Migration {
    @Override
    public int version() {
        return 2;
    }

    @Override
    public String description() {
        return "Extend uzytkownicy, strefy, hulajnogi (rebuild) and przejazdy for stage 2";
    }

    @Override
    public void apply(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement()) {
            // uzytkownicy – SQLite cannot ADD a UNIQUE column, so e-mail uniqueness is a separate index.
            st.execute("ALTER TABLE uzytkownicy ADD COLUMN imie_nazwisko TEXT");
            st.execute("ALTER TABLE uzytkownicy ADD COLUMN email TEXT");
            st.execute("ALTER TABLE uzytkownicy ADD COLUMN telefon TEXT");
            st.execute("ALTER TABLE uzytkownicy ADD COLUMN zgoda_marketing INTEGER NOT NULL DEFAULT 0 "
                    + "CHECK (zgoda_marketing IN (0, 1))");
            st.execute("ALTER TABLE uzytkownicy ADD COLUMN powiadomienia INTEGER NOT NULL DEFAULT 1 "
                    + "CHECK (powiadomienia IN (0, 1))");
            st.execute("ALTER TABLE uzytkownicy ADD COLUMN utworzono TEXT");
            st.execute("CREATE UNIQUE INDEX uq_uzytkownicy_email ON uzytkownicy(email COLLATE NOCASE)");

            // strefy
            st.execute("ALTER TABLE strefy ADD COLUMN typ TEXT NOT NULL DEFAULT 'parkowanie' "
                    + "CHECK (typ IN ('parkowanie', 'popyt', 'obszar'))");
            st.execute("ALTER TABLE strefy ADD COLUMN wielokat TEXT"); // JSON array of [lat, lng]
            st.execute("ALTER TABLE strefy ADD COLUMN kolor TEXT");

            // przejazdy (pakiet_id has no FK: pakiety_uzytkownika is created in migration 3)
            st.execute("ALTER TABLE przejazdy ADD COLUMN status TEXT NOT NULL DEFAULT 'zakonczony' "
                    + "CHECK (status IN ('aktywny', 'wstrzymany', 'zakonczony', 'nieoplacony', 'anulowany'))");
            st.execute("ALTER TABLE przejazdy ADD COLUMN start_szer REAL");
            st.execute("ALTER TABLE przejazdy ADD COLUMN start_dl REAL");
            st.execute("ALTER TABLE przejazdy ADD COLUMN koniec_szer REAL");
            st.execute("ALTER TABLE przejazdy ADD COLUMN koniec_dl REAL");
            st.execute("ALTER TABLE przejazdy ADD COLUMN dystans_km REAL NOT NULL DEFAULT 0");
            st.execute("ALTER TABLE przejazdy ADD COLUMN oplata_dodatkowa REAL NOT NULL DEFAULT 0");
            st.execute("ALTER TABLE przejazdy ADD COLUMN pakiet_id INTEGER");
            st.execute("UPDATE przejazdy SET status = 'anulowany' WHERE zakonczenie IS NULL");
            for (String column : new String[] {"rozpoczecie", "zakonczenie"}) {
                st.execute("UPDATE przejazdy SET " + column + " = CASE "
                        + "WHEN length(replace(" + column + ", ' ', 'T')) = 16 "
                        + "THEN replace(" + column + ", ' ', 'T') || ':00' "
                        + "ELSE replace(" + column + ", ' ', 'T') END "
                        + "WHERE " + column + " IS NOT NULL");
            }
            st.execute("CREATE INDEX idx_przejazdy_status ON przejazdy(status)");
            st.execute("CREATE UNIQUE INDEX uq_przejazdy_aktywny_uzytkownik ON przejazdy(uzytkownik_id) "
                    + "WHERE status IN ('aktywny', 'wstrzymany')");
            st.execute("CREATE UNIQUE INDEX uq_przejazdy_aktywna_hulajnoga ON przejazdy(hulajnoga_id) "
                    + "WHERE status IN ('aktywny', 'wstrzymany')");
        }

        // hulajnogi – CHECK change => rebuild. przejazdy references it by name, so its FKs survive the rename.
        TableRebuild.rebuild(connection, "hulajnogi", """
                CREATE TABLE hulajnogi_new (
                    id INTEGER PRIMARY KEY,
                    kod_qr TEXT NOT NULL UNIQUE,
                    model_id INTEGER NOT NULL,
                    strefa_id INTEGER NOT NULL,
                    bateria INTEGER NOT NULL CHECK (bateria BETWEEN 0 AND 100),
                    status TEXT NOT NULL DEFAULT 'dostepna'
                        CHECK (status IN ('dostepna', 'zarezerwowana', 'w_uzyciu', 'do_naladowania', 'w_serwisie')),
                    szerokosc REAL NOT NULL,
                    dlugosc REAL NOT NULL,
                    numer_seryjny TEXT UNIQUE,
                    data_zakupu TEXT,
                    zarezerwowana_przez INTEGER,
                    zarezerwowana_do TEXT,
                    online INTEGER NOT NULL DEFAULT 1 CHECK (online IN (0, 1)),
                    aktualizacja TEXT,
                    FOREIGN KEY (model_id) REFERENCES modele(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT,
                    FOREIGN KEY (strefa_id) REFERENCES strefy(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT,
                    FOREIGN KEY (zarezerwowana_przez) REFERENCES uzytkownicy(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT
                )
                """,
                List.of("id", "kod_qr", "model_id", "strefa_id", "bateria", "status", "szerokosc", "dlugosc"),
                List.of("CREATE INDEX idx_hulajnogi_model ON hulajnogi(model_id)",
                        "CREATE INDEX idx_hulajnogi_strefa ON hulajnogi(strefa_id)",
                        "CREATE INDEX idx_hulajnogi_status ON hulajnogi(status)",
                        "CREATE INDEX idx_hulajnogi_zarezerwowana_przez ON hulajnogi(zarezerwowana_przez)"));
    }
}
