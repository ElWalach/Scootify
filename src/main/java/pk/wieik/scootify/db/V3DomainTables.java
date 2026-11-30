package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** Migration 3: new stage-2 domain tables (pricing, wallet, fault reports, service tasks, history, contact). */
final class V3DomainTables implements Migration {
    private static final String PRIORITY = "('niski', 'sredni', 'wysoki', 'pilne')";

    @Override
    public int version() {
        return 3;
    }

    @Override
    public String description() {
        return "Domain tables: cennik, pakiety, transakcje, zgloszenia, zadania serwisowe, historia, kontakt";
    }

    @Override
    public void apply(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("""
                    CREATE TABLE cennik (
                        id INTEGER PRIMARY KEY,
                        nazwa TEXT NOT NULL,
                        typ TEXT NOT NULL CHECK (typ IN ('minutowy', 'pakiet', 'abonament')),
                        cena REAL NOT NULL CHECK (cena >= 0),
                        oplata_odblokowanie REAL NOT NULL DEFAULT 0 CHECK (oplata_odblokowanie >= 0),
                        minuty INTEGER CHECK (minuty IS NULL OR minuty > 0),
                        waznosc_dni INTEGER CHECK (waznosc_dni IS NULL OR waznosc_dni > 0),
                        opis TEXT,
                        cechy TEXT, -- JSON list of bullet strings
                        wyrozniony INTEGER NOT NULL DEFAULT 0 CHECK (wyrozniony IN (0, 1)),
                        aktywny INTEGER NOT NULL DEFAULT 1 CHECK (aktywny IN (0, 1)),
                        kolejnosc INTEGER NOT NULL DEFAULT 0
                    )
                    """);

            st.execute("""
                    CREATE TABLE pakiety_uzytkownika (
                        id INTEGER PRIMARY KEY,
                        uzytkownik_id INTEGER NOT NULL,
                        cennik_id INTEGER NOT NULL,
                        pozostale_minuty INTEGER CHECK (pozostale_minuty IS NULL OR pozostale_minuty >= 0),
                        kupiono TEXT NOT NULL,
                        wazny_do TEXT,
                        FOREIGN KEY (uzytkownik_id) REFERENCES uzytkownicy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (cennik_id) REFERENCES cennik(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT
                    )
                    """);

            st.execute("""
                    CREATE TABLE transakcje (
                        id INTEGER PRIMARY KEY,
                        uzytkownik_id INTEGER NOT NULL,
                        typ TEXT NOT NULL CHECK (typ IN ('doladowanie', 'przejazd', 'pakiet', 'kara')),
                        kwota REAL NOT NULL, -- positive = money in, negative = money out
                        przejazd_id INTEGER,
                        opis TEXT,
                        utworzono TEXT NOT NULL,
                        FOREIGN KEY (uzytkownik_id) REFERENCES uzytkownicy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (przejazd_id) REFERENCES przejazdy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT
                    )
                    """);

            st.execute("""
                    CREATE TABLE zgloszenia (
                        id INTEGER PRIMARY KEY,
                        hulajnoga_id INTEGER NOT NULL,
                        zglaszajacy_id INTEGER,
                        kategoria TEXT NOT NULL
                            CHECK (kategoria IN ('bateria', 'hamulec', 'opona', 'oswietlenie', 'kod_qr', 'inne')),
                        opis TEXT,
                        zdjecie TEXT,
                        niezdatna INTEGER NOT NULL DEFAULT 0 CHECK (niezdatna IN (0, 1)),
                        priorytet TEXT NOT NULL CHECK (priorytet IN %s),
                        status TEXT NOT NULL DEFAULT 'nowe'
                            CHECK (status IN ('nowe', 'przypisane', 'w_naprawie', 'rozwiazane')),
                        przypisany_id INTEGER,
                        utworzono TEXT NOT NULL,
                        zaktualizowano TEXT,
                        FOREIGN KEY (hulajnoga_id) REFERENCES hulajnogi(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (zglaszajacy_id) REFERENCES uzytkownicy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (przypisany_id) REFERENCES uzytkownicy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT
                    )
                    """.formatted(PRIORITY));

            st.execute("""
                    CREATE TABLE zadania_serwisowe (
                        id INTEGER PRIMARY KEY,
                        typ TEXT NOT NULL
                            CHECK (typ IN ('bateria', 'naprawa', 'relokacja', 'poza_strefa', 'przeglad')),
                        hulajnoga_id INTEGER,
                        zgloszenie_id INTEGER,
                        przypisany_id INTEGER,
                        strefa_docelowa_id INTEGER,
                        priorytet TEXT NOT NULL CHECK (priorytet IN %s),
                        status TEXT NOT NULL DEFAULT 'otwarte'
                            CHECK (status IN ('otwarte', 'w_toku', 'wykonane', 'anulowane')),
                        notatka TEXT,
                        zdjecie TEXT,
                        utworzono TEXT NOT NULL,
                        wykonano TEXT,
                        FOREIGN KEY (hulajnoga_id) REFERENCES hulajnogi(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (zgloszenie_id) REFERENCES zgloszenia(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (przypisany_id) REFERENCES uzytkownicy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (strefa_docelowa_id) REFERENCES strefy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT
                    )
                    """.formatted(PRIORITY));

            st.execute("""
                    CREATE TABLE relokacje_pojazdy (
                        zadanie_id INTEGER NOT NULL,
                        hulajnoga_id INTEGER NOT NULL,
                        status TEXT NOT NULL CHECK (status IN ('do_pobrania', 'w_vanie', 'dostarczona')),
                        PRIMARY KEY (zadanie_id, hulajnoga_id),
                        FOREIGN KEY (zadanie_id) REFERENCES zadania_serwisowe(id)
                            ON UPDATE CASCADE ON DELETE CASCADE,
                        FOREIGN KEY (hulajnoga_id) REFERENCES hulajnogi(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT
                    )
                    """);

            st.execute("""
                    CREATE TABLE diagnostyka (
                        id INTEGER PRIMARY KEY,
                        hulajnoga_id INTEGER NOT NULL,
                        serwisant_id INTEGER NOT NULL,
                        test TEXT NOT NULL CHECK (test IN ('sygnal', 'swiatla', 'blokada', 'hamulec')),
                        wynik TEXT NOT NULL CHECK (wynik IN ('ok', 'blad')),
                        wykonano TEXT NOT NULL,
                        FOREIGN KEY (hulajnoga_id) REFERENCES hulajnogi(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT,
                        FOREIGN KEY (serwisant_id) REFERENCES uzytkownicy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT
                    )
                    """);

            // encja_id is polymorphic (hulajnogi / zgloszenia / zadania_serwisowe), so it has no FK.
            st.execute("""
                    CREATE TABLE historia_statusow (
                        id INTEGER PRIMARY KEY,
                        encja TEXT NOT NULL CHECK (encja IN ('hulajnoga', 'zgloszenie', 'zadanie')),
                        encja_id INTEGER NOT NULL,
                        z_statusu TEXT,
                        na_status TEXT NOT NULL,
                        zmienil_id INTEGER,
                        notatka TEXT,
                        zmieniono TEXT NOT NULL,
                        FOREIGN KEY (zmienil_id) REFERENCES uzytkownicy(id)
                            ON UPDATE CASCADE ON DELETE RESTRICT
                    )
                    """);

            st.execute("""
                    CREATE TABLE wiadomosci_kontaktowe (
                        id INTEGER PRIMARY KEY,
                        imie TEXT NOT NULL,
                        email TEXT NOT NULL,
                        wiadomosc TEXT NOT NULL,
                        utworzono TEXT NOT NULL,
                        przeczytana INTEGER NOT NULL DEFAULT 0 CHECK (przeczytana IN (0, 1))
                    )
                    """);

            st.execute("CREATE INDEX idx_cennik_typ_aktywny ON cennik(typ, aktywny, kolejnosc)");
            st.execute("CREATE INDEX idx_pakiety_uzytkownik ON pakiety_uzytkownika(uzytkownik_id)");
            st.execute("CREATE INDEX idx_pakiety_cennik ON pakiety_uzytkownika(cennik_id)");
            st.execute("CREATE INDEX idx_transakcje_uzytkownik ON transakcje(uzytkownik_id, utworzono)");
            st.execute("CREATE INDEX idx_transakcje_przejazd ON transakcje(przejazd_id)");
            st.execute("CREATE INDEX idx_zgloszenia_hulajnoga ON zgloszenia(hulajnoga_id)");
            st.execute("CREATE INDEX idx_zgloszenia_status ON zgloszenia(status)");
            st.execute("CREATE INDEX idx_zgloszenia_zglaszajacy ON zgloszenia(zglaszajacy_id)");
            st.execute("CREATE INDEX idx_zgloszenia_przypisany ON zgloszenia(przypisany_id)");
            st.execute("CREATE INDEX idx_zadania_status ON zadania_serwisowe(status)");
            st.execute("CREATE INDEX idx_zadania_hulajnoga ON zadania_serwisowe(hulajnoga_id)");
            st.execute("CREATE INDEX idx_zadania_zgloszenie ON zadania_serwisowe(zgloszenie_id)");
            st.execute("CREATE INDEX idx_zadania_przypisany ON zadania_serwisowe(przypisany_id)");
            st.execute("CREATE INDEX idx_zadania_strefa ON zadania_serwisowe(strefa_docelowa_id)");
            st.execute("CREATE INDEX idx_relokacje_hulajnoga ON relokacje_pojazdy(hulajnoga_id)");
            st.execute("CREATE INDEX idx_diagnostyka_hulajnoga ON diagnostyka(hulajnoga_id)");
            st.execute("CREATE INDEX idx_diagnostyka_serwisant ON diagnostyka(serwisant_id)");
            st.execute("CREATE INDEX idx_historia_encja ON historia_statusow(encja, encja_id)");
            st.execute("CREATE INDEX idx_historia_zmienil ON historia_statusow(zmienil_id)");
        }
    }
}
