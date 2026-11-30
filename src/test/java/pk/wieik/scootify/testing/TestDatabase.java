package pk.wieik.scootify.testing;

import pk.wieik.scootify.db.Database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.stream.Stream;

/** Temp SQLite file for one test class: create in @BeforeAll, close in @AfterAll. */
public final class TestDatabase implements AutoCloseable {
    private final Path dir;
    private final Path file;

    private TestDatabase(Path dir) {
        this.dir = dir;
        this.file = dir.resolve("test.db");
    }

    public static TestDatabase create() throws IOException, SQLException {
        TestDatabase db = new TestDatabase(Files.createTempDirectory("scootify-test-"));
        Database.useFile(db.file);
        System.setProperty(Database.PATH_PROPERTY, db.file.toString());
        Database.initialize();
        return db;
    }

    public Path file() {
        return file;
    }

    @Override
    public void close() throws IOException {
        Database.useFile(null);
        System.clearProperty(Database.PATH_PROPERTY);
        try (Stream<Path> files = Files.walk(dir)) {
            files.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }
}
