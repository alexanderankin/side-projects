package side.scratch.mls;

import lombok.SneakyThrows;
import org.bouncycastle.mls.codec.MLSInputStream;
import org.bouncycastle.mls.codec.MLSMessage;
import org.bouncycastle.mls.codec.MLSOutputStream;
import org.bouncycastle.mls.codec.ProtocolVersion;
import org.bouncycastle.mls.codec.WireFormat;

import java.util.Arrays;

final class MlsWire {
    private static final int MAX_MESSAGE_BYTES = 1024 * 1024;

    private MlsWire() {
    }

    @SneakyThrows
    static byte[] encode(MLSOutputStream.Writable value) {
        byte[] wire = MLSOutputStream.encode(value);
        checkSize(wire);
        return wire;
    }

    static MLSMessage decode(byte[] wire, WireFormat format) {
        checkSize(wire);
        MLSMessage message;
        try {
            message = (MLSMessage) MLSInputStream.decode(wire, MLSMessage.class);
        } catch (Exception e) {
            throw new MlsException("Malformed MLS message", e);
        }
        if (message.version != ProtocolVersion.mls10 || message.wireFormat != format) {
            throw new MlsException("Unexpected MLS version or wire format");
        }
        if (!Arrays.equals(wire, encode(message))) {
            throw new MlsException("Expected one canonical MLS message");
        }
        return message;
    }

    private static void checkSize(byte[] wire) {
        if (wire == null || wire.length < 4 || wire.length > MAX_MESSAGE_BYTES) {
            throw new MlsException("Invalid MLS message size");
        }
    }
}
