package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** Migration 4: delivery data of a relocation vehicle (control photo, delivery point, checklist, delivery time). */
final class V4RelocationDelivery implements Migration {
    @Override
    public int version() {
        return 4;
    }

    @Override
    public String description() {
        return "Relokacje: zdjęcie kontrolne, punkt dostawy, lista kontrolna i czas dostawy pojazdu";
    }

    @Override
    public void apply(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("ALTER TABLE relokacje_pojazdy ADD COLUMN zdjecie TEXT"); // UploadStore name, null until delivered
            st.execute("ALTER TABLE relokacje_pojazdy ADD COLUMN szerokosc REAL");
            st.execute("ALTER TABLE relokacje_pojazdy ADD COLUMN dlugosc REAL");
            st.execute("ALTER TABLE relokacje_pojazdy ADD COLUMN checklista TEXT"); // JSON array of checklist keys
            st.execute("ALTER TABLE relokacje_pojazdy ADD COLUMN dostarczono TEXT");
        }
    }
}
