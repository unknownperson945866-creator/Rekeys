package com.rekeys.sharing;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.rekeys.layout.KeyLayout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

public final class ShareCode {
    private static final Gson GSON = new Gson();
    private static final String PREFIX = "REKEYS1-";
    private static final int MAX_CODE_LENGTH = 200_000;
    private static final int MAX_LAYOUT_BYTES = 1_000_000;
    private static final int MAX_BINDINGS = 2_000;

    private ShareCode() {}

    public static String encode(KeyLayout layout) throws IOException {
        if (layout == null || layout.bindings == null || layout.bindings.size() > MAX_BINDINGS) {
            throw new IOException("Layout is invalid or contains too many bindings.");
        }
        byte[] raw = GSON.toJson(layout).getBytes(StandardCharsets.UTF_8);
        CRC32 crc = new CRC32();
        crc.update(raw);

        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(compressed)) {
            deflater.write(raw);
        }
        return PREFIX + Long.toHexString(crc.getValue()).toUpperCase()
                + "-" + Base64.getUrlEncoder().withoutPadding().encodeToString(compressed.toByteArray());
    }

    public static KeyLayout decode(String code) throws IOException {
        if (code == null || code.length() > MAX_CODE_LENGTH || !code.startsWith(PREFIX)) {
            throw new IOException("Not a valid REKEYS1 share code (or code is too large).");
        }

        String[] parts = code.substring(PREFIX.length()).split("-", 2);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new IOException("Malformed share code.");
        }

        byte[] zipped;
        try {
            zipped = Base64.getUrlDecoder().decode(parts[1]);
        } catch (IllegalArgumentException error) {
            throw new IOException("Invalid share-code encoding.", error);
        }

        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        try (InflaterInputStream inflater = new InflaterInputStream(new ByteArrayInputStream(zipped))) {
            byte[] buffer = new byte[4096];
            int count, total = 0;
            while ((count = inflater.read(buffer)) != -1) {
                total += count;
                if (total > MAX_LAYOUT_BYTES) throw new IOException("Decoded layout is too large.");
                decoded.write(buffer, 0, count);
            }
        } catch (IOException error) {
            throw new IOException("Could not decompress share code: " + error.getMessage(), error);
        }

        byte[] raw = decoded.toByteArray();
        CRC32 crc = new CRC32();
        crc.update(raw);
        long expected;
        try {
            expected = Long.parseUnsignedLong(parts[0], 16);
        } catch (NumberFormatException error) {
            throw new IOException("Invalid share-code checksum.", error);
        }
        if (crc.getValue() != expected) throw new IOException("Share-code integrity check failed.");

        KeyLayout layout;
        try {
            layout = GSON.fromJson(new String(raw, StandardCharsets.UTF_8), KeyLayout.class);
        } catch (JsonParseException error) {
            throw new IOException("Share code does not contain valid layout data.", error);
        }
        if (layout == null || layout.bindings == null || layout.bindings.size() > MAX_BINDINGS) {
            throw new IOException("Imported layout is invalid or contains too many bindings.");
        }

        layout.id = UUID.randomUUID().toString();
        if (layout.name == null || layout.name.isBlank()) layout.name = "Imported Layout";
        if (layout.name.length() > 48) layout.name = layout.name.substring(0, 48);
        if (layout.activationKey == null || layout.activationKey.isBlank()) {
            layout.activationKey = "key.keyboard.unknown";
        }
        return layout;
    }
}
