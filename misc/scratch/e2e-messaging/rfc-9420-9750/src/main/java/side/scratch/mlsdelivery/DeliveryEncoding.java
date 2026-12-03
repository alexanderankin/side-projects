package side.scratch.mlsdelivery;

import java.util.Base64;
import java.util.regex.Pattern;

public final class DeliveryEncoding {
    public static final int MAX_WIRE_BYTES = 1024 * 1024;
    private static final int MAX_BASE64_CHARS = 4 * ((MAX_WIRE_BYTES + 2) / 3);
    private static final Pattern GROUP_ID = Pattern.compile("[0-9a-f]{64}");

    private DeliveryEncoding() {
    }

    public static String groupId(String id) {
        if (id == null || !GROUP_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Expected a group ID of 64 lowercase hex digits");
        }
        return id;
    }

    public static String encode(byte[] wire) {
        return Base64.getEncoder().encodeToString(wire);
    }

    public static byte[] decode(String wire) {
        if (wire == null || wire.length() > MAX_BASE64_CHARS) {
            throw new IllegalArgumentException("Invalid delivery payload size");
        }
        byte[] decoded = Base64.getDecoder().decode(wire);
        if (decoded.length == 0 || decoded.length > MAX_WIRE_BYTES) {
            throw new IllegalArgumentException("Invalid delivery payload size");
        }
        return decoded;
    }
}
