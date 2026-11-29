package side.scratch.mls;

import org.bouncycastle.mls.crypto.Secret;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class KeyScheduleTest {
    @Test
    void expandWithLabelMatchesTheMlsWorkingGroupVector() throws Exception {
        // mlswg/mls-implementations@2034fe72, crypto-basics.json, cipher_suite 1
        var hex = HexFormat.of();
        byte[] secret = hex.parseHex("1499360a561335f4ef51d0a1b0d586900dc8007ae405b1ab79bf4207bb3d67e4");
        byte[] context = hex.parseHex("2ff8c1f9d9c1248f82e372ddb5791c771695e01882abca6a64097bd2f04c971f");
        byte[] expected = hex.parseHex("c1e8eb360391526c0c64039f13e0c5b1");

        var suite = CipherSuite.X25519_ED25519;
        synchronized (suite) {
            assertArrayEquals(expected, suite.engine().getKDF().expandWithLabel(secret, "ExpandWithLabel", context, 16));
        }
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void secretTreeSeparatesKeyNonceAndNextGeneration(CipherSuite suite) throws Exception {
        synchronized (suite) {
            var engine = suite.engine();
            var chain = new Secret(new byte[engine.getKDF().getHashLength()]);
            byte[] firstKey = chain.deriveTreeSecret(engine, "key", 0, 16).value();
            byte[] firstNonce = chain.deriveTreeSecret(engine, "nonce", 0, 16).value();
            var nextChain = chain.deriveTreeSecret(engine, "secret", 0, engine.getKDF().getHashLength());
            byte[] secondKey = nextChain.deriveTreeSecret(engine, "key", 1, 16).value();

            assertFalse(Arrays.equals(firstKey, firstNonce));
            assertFalse(Arrays.equals(firstKey, secondKey));
        }
    }
}
