package side.scratch.signal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.AEADBadTagException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.SecureRandom;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DoubleRatchetTest {
    private static final byte[] AD = bytes("Alice and Bob");
    private KeyPair bobInitialKey;
    private DoubleRatchet alice;
    private DoubleRatchet bob;

    @BeforeEach
    void initialize() throws GeneralSecurityException {
        byte[] sharedSecret = new byte[32];
        new SecureRandom().nextBytes(sharedSecret);
        bobInitialKey = DoubleRatchet.generateRatchetKeyPair();
        alice = DoubleRatchet.initiator(sharedSecret, bobInitialKey.getPublic());
        bob = DoubleRatchet.responder(sharedSecret, bobInitialKey);
    }

    @Test
    void advancesMessageKeysWithinAChainAndRotatesDhKeysOnReplies() throws GeneralSecurityException {
        var first = alice.encrypt(bytes("one"), AD);
        var second = alice.encrypt(bytes("two"), AD);

        assertEquals(first.getHeader().getRatchetKey(), second.getHeader().getRatchetKey());
        assertEquals(0, first.getHeader().getMessageNumber());
        assertEquals(1, second.getHeader().getMessageNumber());
        assertArrayEquals(bytes("one"), bob.decrypt(first, AD));
        assertArrayEquals(bytes("two"), bob.decrypt(second, AD));

        var reply = bob.encrypt(bytes("Bob replies"), AD);
        assertNotEquals(bobInitialKey.getPublic(), reply.getHeader().getRatchetKey());
        assertArrayEquals(bytes("Bob replies"), alice.decrypt(reply, AD));

        var next = alice.encrypt(bytes("Alice replies"), AD);
        assertNotEquals(first.getHeader().getRatchetKey(), next.getHeader().getRatchetKey());
        assertEquals(2, next.getHeader().getPreviousChainLength());
        assertEquals(0, next.getHeader().getMessageNumber());
        assertArrayEquals(bytes("Alice replies"), bob.decrypt(next, AD));
    }

    @Test
    void failedAuthenticationLeavesTheRatchetReadyToReceiveTheOriginalMessage() throws GeneralSecurityException {
        var first = alice.encrypt(bytes("one"), AD);
        var damaged = first.getCiphertext().clone();
        damaged[0] ^= 1;
        var forged = new DoubleRatchet.Message().setHeader(first.getHeader()).setCiphertext(damaged);

        assertThrows(AEADBadTagException.class, () -> bob.decrypt(forged, AD));
        assertThrows(AEADBadTagException.class, () -> bob.decrypt(first, bytes("different context")));
        assertArrayEquals(bytes("one"), bob.decrypt(first, AD));
    }

    @Test
    void requiresInOrderDeliveryAndRejectsReplay() throws GeneralSecurityException {
        var first = alice.encrypt(bytes("one"), AD);
        var second = alice.encrypt(bytes("two"), AD);

        assertThrows(GeneralSecurityException.class, () -> bob.decrypt(second, AD));
        assertArrayEquals(bytes("one"), bob.decrypt(first, AD));
        assertThrows(GeneralSecurityException.class, () -> bob.decrypt(first, AD));
        assertArrayEquals(bytes("two"), bob.decrypt(second, AD));
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
