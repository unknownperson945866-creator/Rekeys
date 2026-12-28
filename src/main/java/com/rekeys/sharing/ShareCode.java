package com.rekeys.sharing;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.rekeys.layout.KeyLayout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

public final class ShareCode {
    public static final int MAX_CODE_LENGTH = 2_000_000;
    public static final int MAX_LAYOUT_BYTES = 1_000_000;
    public static final int MAX_BINDINGS = 4_096;
    private static final Gson GSON = new Gson();
    private static final String PREFIX = "REKEYS1-";

    private ShareCode() {}

    public static String encode(KeyLayout layout) throws IOException {
        validateLayout(layout);
        byte[] raw = GSON.toJson(layout).getBytes(StandardCharsets.UTF_8);
        if (raw.length > MAX_LAYOUT_BYTES) throw new IOException("Layout data exceeds the 1 MB limit.");
        CRC32 crc = new CRC32();
        crc.update(raw);
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream deflater = new DeflaterOutputStream(compressed)) {
            deflater.write(raw);
        }
        String code = PREFIX + String.format("%08X", crc.getValue()) + "-"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(compressed.toByteArray());
        if (code.length() > MAX_CODE_LENGTH) throw new IOException("Generated share code exceeds the size limit.");
        return code;
    }

    public static KeyLayout decode(String code) throws IOException {
        if (code == null || code.isBlank()) throw new IOException("Share code is empty.");
        if (code.length() > MAX_CODE_LENGTH) throw new IOException("Share code exceeds the 2 MB input limit.");
        if (!code.startsWith(PREFIX)) throw new IOException("Unsupported share-code version. Expected REKEYS1.");

        String[] parts = code.substring(PREFIX.length()).split("-", 2);
        if (parts.length != 2 || !parts[0].matches("[0-9A-Fa-f]{1,8}") || parts[1].isBlank()) {
            throw new IOException("Malformed REKEYS1 header or checksum.");
        }

        final byte[] zipped;
        try {
            zipped = Base64.getUrlDecoder().decode(parts[1]);
        } catch (IllegalArgumentException error) {
            throw new IOException("Share code contains invalid URL-safe Base64.", error);
        }
        if (zipped.length == 0) throw new IOException("Compressed share-code payload is empty.");

        ByteArrayOutputStream decoded = new ByteArrayOutputStream();
        try (InflaterInputStream inflater = new InflaterInputStream(new ByteArrayInputStream(zipped))) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = inflater.read(buffer)) != -1) {
                if (decoded.size() + count > MAX_LAYOUT_BYTES) {
                    throw new IOException("Decompressed layout exceeds the 1 MB safety limit.");
                }
                decoded.write(buffer, 0, count);
            }
        } catch (IOException error) {
            if (error.getMessage() != null && error.getMessage().contains("safety limit")) throw error;
            throw new IOException("Could not decompress share code. The compressed payload is truncated or corrupt.", error);
        }

        byte[] raw = decoded.toByteArray();
        CRC32 crc = new CRC32();
        crc.update(raw);
        long expected;
        try {
            expected = Long.parseUnsignedLong(parts[0], 16);
        } catch (NumberFormatException error) {
            throw new IOException("Checksum must be a hexadecimal CRC32 value.", error);
        }
        if (expected > 0xFFFF_FFFFL || crc.getValue() != expected) {
            throw new IOException("Share-code CRC32 integrity check failed. The code may have been altered.");
        }

        final String json;
        try {
            json = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(raw)).toString();
        } catch (CharacterCodingException error) {
            throw new IOException("Decompressed layout is not valid UTF-8.", error);
        }

        final KeyLayout layout;
        try {
            layout = GSON.fromJson(json, KeyLayout.class);
        } catch (JsonParseException | IllegalStateException error) {
            throw new IOException("Share code contains invalid layout JSON.", error);
        }
        validateLayout(layout);
        layout.id = UUID.randomUUID().toString();
        if (layout.name == null || layout.name.isBlank()) layout.name = "Imported Layout";
        if (layout.name.length() > 48) layout.name = layout.name.substring(0, 48);
        if (layout.activationKey == null || layout.activationKey.isBlank()) {
            layout.activationKey = "key.keyboard.unknown";
        }
        return layout;
    }

    private static void validateLayout(KeyLayout layout) throws IOException {
        if (layout == null) throw new IOException("Layout JSON is empty or null.");
        if (layout.bindings == null) throw new IOException("Layout is missing its bindings object.");
        if (layout.bindings.size() > MAX_BINDINGS) {
            throw new IOException("Layout contains more than " + MAX_BINDINGS + " bindings.");
        }
        for (Map.Entry<String, String> entry : layout.bindings.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                throw new IOException("Layout contains an empty binding identifier.");
            }
            if (entry.getValue() == null || entry.getValue().isBlank()) {
                throw new IOException("Layout contains an empty key value for " + entry.getKey() + ".");
            }
        }
    }
}
