package side.scratch.mls;

import lombok.Data;
import lombok.experimental.Accessors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupSessionTest {
    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void validatesTrustedCredentialAndKeyPackageSignatureBeforeStaging(CipherSuite suite) {
        var keys = new HashMap<String, byte[]>();
        AuthenticationService authentication = (id, requested, key) -> suite == requested && Arrays.equals(keys.get(id), key);
        var alice = new MlsDevice("alice", suite, authentication);
        var bob = new MlsDevice("bob", suite, authentication);
        keys.put("alice", alice.getSignaturePublicKey());
        keys.put("bob", bob.getSignaturePublicKey());
        var group = alice.createGroup();
        var bobPackage = bob.issueKeyPackage().getKeyPackage();
        var impostor = new MlsDevice("bob", suite, authentication);
        var otherSuite = suite == CipherSuite.X25519_ED25519 ? CipherSuite.ML_KEM_768_ML_DSA_65 : CipherSuite.X25519_ED25519;
        var wrongSuite = new MlsDevice("bob", otherSuite, authentication);
        var badSignature = bobPackage.clone();
        badSignature[badSignature.length - 1] ^= 1;

        assertThrows(MlsException.class, () -> group.prepareAdd(impostor.issueKeyPackage().getKeyPackage()));
        assertThrows(MlsException.class, () -> group.prepareAdd(wrongSuite.issueKeyPackage().getKeyPackage()));
        assertThrows(MlsException.class, () -> group.prepareAdd(badSignature));
        assertEquals(0, group.getEpoch());

        group.applyCommit(group.prepareAdd(bobPackage).getCommit());
        assertEquals(List.of("alice", "bob"), group.getMembers());
        assertThrows(MlsException.class, () -> group.prepareAdd(bob.issueKeyPackage().getKeyPackage()));
        assertThrows(MlsException.class, () -> group.prepareRemove("alice"));
        assertThrows(MlsException.class, () -> group.prepareRemove("missing"));
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void authenticatesVisibleMetadataAndAllowsRetryAfterBadCiphertext(CipherSuite suite) {
        var pair = pair(suite);
        var plaintext = bytes("private payload");
        var aad = bytes("visible-metadata");
        var wire = pair.alice.encrypt(plaintext, aad);
        var tampered = wire.clone();
        int metadataOffset = new String(wire, StandardCharsets.ISO_8859_1).indexOf("visible-metadata");
        assertTrue(metadataOffset >= 0);
        tampered[metadataOffset] ^= 1;

        assertThrows(MlsException.class, () -> pair.bob.decrypt(tampered));
        var opened = pair.bob.decrypt(wire);
        assertEquals("alice", opened.getSender());
        assertArrayEquals(aad, opened.getAuthenticatedData());
        assertArrayEquals(plaintext, opened.getPlaintext());
        assertThrows(MlsException.class, () -> pair.bob.decrypt(wire));
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void retainsSkippedGenerationsUntilTheyAreRead(CipherSuite suite) {
        var pair = pair(suite);
        var first = pair.alice.encrypt(bytes("first"), new byte[0]);
        var second = pair.alice.encrypt(bytes("second"), new byte[0]);
        var third = pair.alice.encrypt(bytes("third"), new byte[0]);

        assertArrayEquals(bytes("third"), pair.bob.decrypt(third).getPlaintext());
        assertArrayEquals(bytes("first"), pair.bob.decrypt(first).getPlaintext());
        assertArrayEquals(bytes("second"), pair.bob.decrypt(second).getPlaintext());
        assertThrows(MlsException.class, () -> pair.bob.decrypt(third));
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void rejectsTamperedCommitAndKeepsStagedStateForTheAuthenticOne(CipherSuite suite) {
        var pair = pair(suite);
        var prepared = pair.alice.prepareUpdate();
        var update = prepared.getCommit();
        var tampered = update.clone();
        tampered[tampered.length - 1] ^= 1;
        prepared.setCommit(tampered);

        assertThrows(MlsException.class, () -> pair.alice.applyCommit(tampered));
        assertThrows(MlsException.class, () -> pair.bob.applyCommit(tampered));
        assertEquals(1, pair.alice.getEpoch());
        assertEquals(1, pair.bob.getEpoch());

        pair.alice.applyCommit(update);
        pair.bob.applyCommit(update);
        assertEquals(2, pair.bob.getEpoch());
        assertArrayEquals(pair.alice.getEpochAuthenticator(), pair.bob.getEpochAuthenticator());
    }

    private Pair pair(CipherSuite suite) {
        var keys = new HashMap<String, byte[]>();
        AuthenticationService authentication = (id, requested, key) -> suite == requested && Arrays.equals(keys.get(id), key);
        var aliceDevice = new MlsDevice("alice", suite, authentication);
        var bobDevice = new MlsDevice("bob", suite, authentication);
        keys.put("alice", aliceDevice.getSignaturePublicKey());
        keys.put("bob", bobDevice.getSignaturePublicKey());
        var alice = aliceDevice.createGroup();
        var request = bobDevice.issueKeyPackage();
        var commit = alice.prepareAdd(request.getKeyPackage());
        alice.applyCommit(commit.getCommit());
        return new Pair().setAlice(alice).setBob(request.acceptWelcome(alice.getGroupId(), "alice", commit.getWelcome()));
    }

    private byte[] bytes(String message) {
        return message.getBytes(StandardCharsets.UTF_8);
    }

    @Data
    @Accessors(chain = true)
    private static final class Pair {
        private GroupSession alice;
        private GroupSession bob;
    }
}
