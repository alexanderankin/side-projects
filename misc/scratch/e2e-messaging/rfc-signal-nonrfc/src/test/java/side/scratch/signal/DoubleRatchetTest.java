package side.scratch.signal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.AEADBadTagException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;

import static org.junit.jupiter.api.Assertions.*;

class DoubleRatchetTest {
    private static final byte[] AD = "Alice and Bob".getBytes(StandardCharsets.UTF_8);
    private KeyPair bobInitialKey;
    private DoubleRatchet alice;
    private DoubleRatchet bob;

    @BeforeEach
    void initialize() {
        byte[] sharedSecret = new byte[32];
        new SecureRandom().nextBytes(sharedSecret);
        bobInitialKey = DoubleRatchet.generateRatchetKeyPair();
        alice = DoubleRatchet.initiator(sharedSecret, bobInitialKey.getPublic());
        bob = DoubleRatchet.responder(sharedSecret, bobInitialKey);
    }

    @Test
    void advancesMessageKeysWithinAChainAndRotatesDhKeysOnReplies() {
        var first = alice.encrypt("one".getBytes(StandardCharsets.UTF_8), AD);
        var second = alice.encrypt("two".getBytes(StandardCharsets.UTF_8), AD);

        assertEquals(first.getHeader().getRatchetKey(), second.getHeader().getRatchetKey());
        assertEquals(0, first.getHeader().getMessageNumber());
        assertEquals(1, second.getHeader().getMessageNumber());
        assertArrayEquals("one".getBytes(StandardCharsets.UTF_8), bob.decrypt(first, AD));
        assertArrayEquals("two".getBytes(StandardCharsets.UTF_8), bob.decrypt(second, AD));

        var reply = bob.encrypt("Bob replies".getBytes(StandardCharsets.UTF_8), AD);
        assertNotEquals(bobInitialKey.getPublic(), reply.getHeader().getRatchetKey());
        assertArrayEquals("Bob replies".getBytes(StandardCharsets.UTF_8), alice.decrypt(reply, AD));

        var next = alice.encrypt("Alice replies".getBytes(StandardCharsets.UTF_8), AD);
        assertNotEquals(first.getHeader().getRatchetKey(), next.getHeader().getRatchetKey());
        assertEquals(2, next.getHeader().getPreviousChainLength());
        assertEquals(0, next.getHeader().getMessageNumber());
        assertArrayEquals("Alice replies".getBytes(StandardCharsets.UTF_8), bob.decrypt(next, AD));
    }

    @Test
    void failedAuthenticationLeavesTheRatchetReadyToReceiveTheOriginalMessage() {
        var first = alice.encrypt("one".getBytes(StandardCharsets.UTF_8), AD);
        var damaged = first.getCiphertext().clone();
        damaged[0] ^= 1;
        var forged = new DoubleRatchet.Message().setHeader(first.getHeader()).setCiphertext(damaged);

        assertThrows(AEADBadTagException.class, () -> bob.decrypt(forged, AD));
        assertThrows(AEADBadTagException.class, () -> bob.decrypt(first, "different context".getBytes(StandardCharsets.UTF_8)));
        assertArrayEquals("one".getBytes(StandardCharsets.UTF_8), bob.decrypt(first, AD));
    }

    @Test
    void requiresInOrderDeliveryAndRejectsReplay() {
        var first = alice.encrypt("one".getBytes(StandardCharsets.UTF_8), AD);
        var second = alice.encrypt("two".getBytes(StandardCharsets.UTF_8), AD);

        assertThrows(IllegalStateException.class, () -> bob.decrypt(second, AD));
        assertArrayEquals("one".getBytes(StandardCharsets.UTF_8), bob.decrypt(first, AD));
        assertThrows(IllegalStateException.class, () -> bob.decrypt(first, AD));
        assertArrayEquals("two".getBytes(StandardCharsets.UTF_8), bob.decrypt(second, AD));
    }

}
