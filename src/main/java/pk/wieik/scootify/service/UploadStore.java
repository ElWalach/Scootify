package pk.wieik.scootify.service;

import pk.wieik.scootify.db.Database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.regex.Pattern;

/** Uploaded images live in {@code <directory of the DB file>/uploads/} under server-generated UUID names. */
public class UploadStore {
    public static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final Pattern NAME = Pattern.compile("[a-f0-9-]{1,64}\\.(jpg|png)");

    /** Only names this store could have generated; anything else (traversal, odd extensions) is rejected. */
    public static boolean isValidName(String name) {
        return name != null && NAME.matcher(name).matches();
    }

    /** "jpg" or "png" when the leading bytes are a JPEG / PNG signature, otherwise null. */
    public static String detectExtension(byte[] data) {
        if (data.length >= 3 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        if (data.length >= png.length) {
            for (int i = 0; i < png.length; i++) {
                if (data[i] != png[i]) return null;
            }
            return "png";
        }
        return null;
    }

    public static String contentType(String name) {
        return name.endsWith(".png") ? "image/png" : "image/jpeg";
    }

    public Path directory() {
        return Database.getDatabaseFile().getParent().resolve("uploads");
    }

    /** Writes the bytes under a fresh random name and returns it. */
    public String save(byte[] data, String extension) throws IOException {
        Path dir = directory();
        Files.createDirectories(dir);
        String name = UUID.randomUUID() + "." + extension;
        Files.write(dir.resolve(name), data);
        return name;
    }

    /** Resolves an already validated name to its file. */
    public Path resolve(String name) {
        if (!isValidName(name)) throw new IllegalArgumentException("Nieprawidłowa nazwa pliku");
        return directory().resolve(name);
    }

    public void deleteQuietly(String name) {
        if (!isValidName(name)) return;
        try {
            Files.deleteIfExists(resolve(name));
        } catch (IOException ignored) {
            // orphaned file is harmless
        }
    }
}
