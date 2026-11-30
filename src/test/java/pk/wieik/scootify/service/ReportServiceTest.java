package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportServiceTest {
    @ParameterizedTest
    @CsvSource({
            "hamulec,false,pilne", "hamulec,true,pilne",
            "opona,false,wysoki", "opona,true,wysoki",
            "oswietlenie,false,wysoki", "oswietlenie,true,wysoki",
            "bateria,false,sredni", "bateria,true,wysoki",
            "kod_qr,false,niski", "kod_qr,true,wysoki",
            "inne,false,niski", "inne,true,wysoki"})
    void priorityMatrix(String kategoria, boolean niezdatna, String expected) {
        assertEquals(expected, ReportService.priority(kategoria, niezdatna));
    }

    @Test
    void detectsJpegAndPngByMagicBytes() {
        assertEquals("jpg", UploadStore.detectExtension(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00}));
        assertEquals("png", UploadStore.detectExtension(
                new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0}));
        assertNull(UploadStore.detectExtension("GIF89a".getBytes()));
        assertNull(UploadStore.detectExtension("<?php echo 1;".getBytes()));
        assertNull(UploadStore.detectExtension(new byte[] {(byte) 0x89, 'P', 'N', 'G'}));
        assertNull(UploadStore.detectExtension(new byte[0]));
    }

    @Test
    void acceptsOnlyGeneratedStyleNames() {
        assertTrue(UploadStore.isValidName("0f3a9c1e-1b2d-4c5e-8f90-a1b2c3d4e5f6.jpg"));
        assertTrue(UploadStore.isValidName("abc123.png"));
        assertFalse(UploadStore.isValidName("../etc/passwd"));
        assertFalse(UploadStore.isValidName("..%2Fa.jpg"));
        assertFalse(UploadStore.isValidName("a/b.jpg"));
        assertFalse(UploadStore.isValidName("ABC.jpg"));
        assertFalse(UploadStore.isValidName("abc.gif"));
        assertFalse(UploadStore.isValidName("abc.jpg\n"));
        assertFalse(UploadStore.isValidName(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"x.jpg", "x.png"})
    void contentTypeFollowsExtension(String name) {
        assertEquals(name.endsWith("png") ? "image/png" : "image/jpeg", UploadStore.contentType(name));
    }
}
