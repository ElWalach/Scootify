package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.repository.RelocationRepository.Zone;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RelocationServiceTest {
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3, 4};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 9, 9};

    @Test
    void checklistNeedsEveryKnownKeyAndNothingElse() {
        Map<String, String> errors = new HashMap<>();
        assertEquals(List.of("nie_blokuje_chodnika", "stoi_pionowo", "w_strefie"),
                RelocationService.checklist("[\"nie_blokuje_chodnika\",\"stoi_pionowo\",\"w_strefie\"]", errors));
        assertTrue(errors.isEmpty());

        assertNull(RelocationService.checklist("[\"stoi_pionowo\",\"w_strefie\"]", errors));
        assertTrue(errors.containsKey("checklista"), "a missing item is refused");

        errors.clear();
        assertNull(RelocationService.checklist("[\"nie_blokuje_chodnika\",\"stoi_pionowo\",\"w_strefie\",\"x\"]", errors));
        assertTrue(errors.containsKey("checklista"), "an unknown key is refused");

        for (String raw : new String[] {null, " ", "{}", "\"w_strefie\"", "[1,2,3]", "[\"w_strefie\"", "[null]"}) {
            errors.clear();
            assertNull(RelocationService.checklist(raw, errors), String.valueOf(raw));
            assertTrue(errors.containsKey("checklista"), String.valueOf(raw));
        }
    }

    @Test
    void photoMustBeJpegOrPngBothByMagicBytesAndDeclaredType() {
        Map<String, String> errors = new HashMap<>();
        assertEquals("jpg", RelocationService.photoExtension(JPEG, "image/jpeg", errors));
        assertEquals("png", RelocationService.photoExtension(PNG, "image/png", errors));
        assertTrue(errors.isEmpty());

        assertNull(RelocationService.photoExtension(JPEG, "image/png", errors), "declared type disagrees");
        assertNull(RelocationService.photoExtension(PNG, "image/jpeg", errors), "declared type disagrees");
        assertNull(RelocationService.photoExtension("text".getBytes(), "image/jpeg", errors), "not an image");
        assertNull(RelocationService.photoExtension(JPEG, "application/pdf", errors), "wrong content type");
        assertNull(RelocationService.photoExtension(new byte[0], "image/jpeg", errors), "empty");
        assertNull(RelocationService.photoExtension(null, null, errors), "missing");
        assertTrue(errors.containsKey("zdjecie"));
    }

    @Test
    void coordinatesAreRequiredFiniteAndInRange() {
        Map<String, String> errors = new HashMap<>();
        assertEquals(52.23, RelocationService.coordinate(" 52.23 ", "szerokosc", -90, 90, errors), 1e-9);
        assertTrue(errors.isEmpty());
        for (String raw : new String[] {null, "", "abc", "NaN", "Infinity", "91"}) {
            errors.clear();
            RelocationService.coordinate(raw, "szerokosc", -90, 90, errors);
            assertTrue(errors.containsKey("szerokosc"), String.valueOf(raw));
        }
        errors.clear();
        RelocationService.coordinate("181", "dlugosc", -180, 180, errors);
        assertTrue(errors.containsKey("dlugosc"));
    }

    @Test
    void outsideMessageGivesTheDistanceToTheZoneCentre() {
        Zone zone = new Zone(1, "Centrum", List.of(new double[] {52.225, 21.005}, new double[] {52.225, 21.015},
                new double[] {52.235, 21.015}, new double[] {52.235, 21.005}));
        String message = RelocationService.outsideMessage(zone, 52.2400, 21.0100);
        assertTrue(message.contains("„Centrum”"), message);
        Matcher m = Pattern.compile("(\\d+) m od jej środka").matcher(message);
        assertTrue(m.find(), message);
        int metres = Integer.parseInt(m.group(1));
        assertTrue(metres > 1000 && metres < 1200, "about 0.01 degrees of latitude: " + metres);

        Zone empty = new Zone(2, "Pusta", List.of());
        assertFalse(RelocationService.outsideMessage(empty, 52.24, 21.01).contains("m od"));
    }
}
