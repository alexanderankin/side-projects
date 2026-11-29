package side.scratch.mls;

import org.bouncycastle.mls.codec.WireFormat;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MlsWireTest {
    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void keyPackagesUseTheMlsCodec(CipherSuite suite) {
        var wire = keyPackage(suite);
        var decoded = MlsWire.decode(wire, WireFormat.mls_key_package);
        assertArrayEquals(wire, MlsWire.encode(decoded));
        assertThrows(MlsException.class, () -> MlsWire.decode(wire, WireFormat.mls_welcome));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3, 4, 32, 1024 * 1024 + 1})
    void rejectsIncompleteOrOversizedInput(int length) {
        var wire = new byte[length];
        assertThrows(MlsException.class, () -> MlsWire.decode(wire, WireFormat.mls_key_package));
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void rejectsTrailingBytesTruncationAndUnknownVersions(CipherSuite suite) {
        var original = keyPackage(suite);
        var trailing = Arrays.copyOf(original, original.length + 1);
        assertThrows(MlsException.class, () -> MlsWire.decode(trailing, WireFormat.mls_key_package));

        var truncated = Arrays.copyOf(original, original.length - 1);
        assertThrows(MlsException.class, () -> MlsWire.decode(truncated, WireFormat.mls_key_package));

        original[1] = 99;
        assertThrows(MlsException.class, () -> MlsWire.decode(original, WireFormat.mls_key_package));
    }

    private byte[] keyPackage(CipherSuite suite) {
        return new MlsDevice("bob", suite, (id, requested, key) -> false).issueKeyPackage().getKeyPackage();
    }
}
