package side.scratch.mls;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static side.scratch.mls.InMemoryMessaging.assertSameEpoch;
import static side.scratch.mls.InMemoryMessaging.bytes;

class MemberRemovedTest {
    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void removedDeviceCanReadItsQueuedHistoryAndLosesAccessAtTheRemove(CipherSuite suite) {
        var delivery = new InMemoryMessaging(suite);
        var alice = delivery.enroll("alice").createGroup();
        var bobDevice = delivery.enroll("bob");
        var bob = delivery.invite(alice, "alice", bobDevice);
        var carol = delivery.invite(alice, "alice", delivery.enroll("carol"));
        delivery.sync("bob", bob);

        delivery.send("alice", alice, "before removal");
        byte[] staleMessage = bob.encrypt(bytes("old epoch"), new byte[0]);
        assertTrue(delivery.publishCommit(alice, alice.prepareRemove("bob")));
        assertEquals(List.of("before removal"), delivery.sync("carol", carol));
        delivery.sync("alice", alice);

        assertEquals(List.of("alice", "carol"), carol.getMembers());
        assertSameEpoch(alice, carol);
        assertThrows(MlsException.class, () -> carol.decrypt(staleMessage));

        assertEquals(List.of("before removal"), delivery.sync("bob", bob));
        assertFalse(bob.isActive());
        var after = alice.encrypt(bytes("after removal"), new byte[0]);
        assertEquals("after removal", InMemoryMessaging.text(carol.decrypt(after).getPlaintext()));
        assertThrows(MlsException.class, () -> bob.decrypt(after));
        assertThrows(MlsException.class, () -> bob.encrypt(bytes("from removed device"), new byte[0]));

        var rejoinedBob = delivery.invite(alice, "alice", bobDevice);
        delivery.sync("carol", carol);
        assertSameEpoch(carol, rejoinedBob);
        assertThrows(MlsException.class, () -> rejoinedBob.decrypt(after));
    }
}
