package com.rekeys.sharing;

import com.rekeys.layout.KeyLayout;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ShareCodeTest {
    @Test
    void freshlyExportedCodeCanBeDecodedForImport() throws Exception {
        KeyLayout original = new KeyLayout();
        original.name = "Touch Layout";
        original.activationKey = "key.keyboard.f6";
        original.bindings.put("key.forward", "key.keyboard.w");
        original.bindings.put("key.jump", "key.keyboard.space");
        original.bindings.put("key.attack", "key.mouse.left");
        original.bindings.put("key.sprint", "key.keyboard.unbound");

        String exported = ShareCode.encode(original);
        KeyLayout imported = ShareCode.decode(exported);

        assertEquals(original.name, imported.name);
        assertEquals(original.activationKey, imported.activationKey);
        assertEquals(original.bindings, imported.bindings);
        assertNotEquals(original.id, imported.id);
    }

    @Test
    void supportsHundredsOfBindingsWithoutTruncation() throws Exception {
        KeyLayout original = new KeyLayout();
        for (int i = 0; i < 600; i++) original.bindings.put("mod.control." + i, "key.keyboard.f" + ((i % 12) + 1));
        String exported = ShareCode.encode(original);
        assertTrue(exported.length() > 32);
        assertEquals(original.bindings, ShareCode.decode(exported).bindings);
    }

    @Test
    void rejectsInvalidBase64() {
        assertThrows(java.io.IOException.class, () -> ShareCode.decode("REKEYS1-1234-%%%"));
    }

    @Test
    void rejectsTruncatedCompressedPayload() {
        assertThrows(java.io.IOException.class, () -> ShareCode.decode("REKEYS1-00000000-eA"));
    }

    @Test
    void rejectsCorruptedChecksum() throws Exception {
        KeyLayout original = new KeyLayout();
        original.bindings.put("key.forward", "key.keyboard.w");
        String exported = ShareCode.encode(original);
        String corrupted = "REKEYS1-00000000-" + exported.substring(exported.indexOf('-', 8) + 1);
        assertThrows(java.io.IOException.class, () -> ShareCode.decode(corrupted));
    }

    @Test
    void rejectsOversizedInput() {
        assertThrows(java.io.IOException.class, () -> ShareCode.decode("REKEYS1-" + "A".repeat(ShareCode.MAX_CODE_LENGTH)));
    }

    @Test
    void rejectsEmptyLayoutsWithNoBindingsOnlyAtImportLayerNotCodec() throws Exception {
        KeyLayout empty = new KeyLayout();
        assertTrue(ShareCode.decode(ShareCode.encode(empty)).bindings.isEmpty());
    }

    @Test
    void rejectsInvalidJsonAfterValidChecksumAndCompression() {
        assertThrows(java.io.IOException.class, () -> ShareCode.decode(envelope("{not-json")));
    }

    private static String envelope(String json) {
        byte[] raw = json.getBytes(StandardCharsets.UTF_8);
        CRC32 crc = new CRC32();
        crc.update(raw);
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(compressed)) {
            deflater.write(raw);
        } catch (Exception error) {
            throw new AssertionError(error);
        }
        return "REKEYS1-" + String.format("%08X", crc.getValue()) + "-"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(compressed.toByteArray());
    }
}
