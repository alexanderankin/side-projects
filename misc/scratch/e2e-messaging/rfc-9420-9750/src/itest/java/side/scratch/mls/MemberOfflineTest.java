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

class MemberOfflineTest {
    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void offlineDeviceCatchesUpInOrderAcrossAnAddAndAnUpdate(CipherSuite suite) {
        var delivery = new InMemoryMessaging(suite);
        var alice = delivery.enroll("alice").createGroup();
        var bob = delivery.invite(alice, "alice", delivery.enroll("bob"));

        delivery.send("alice", alice, "before Carol joined");
        var carol = delivery.invite(alice, "alice", delivery.enroll("carol"));
        delivery.send("carol", carol, "Carol is here");

        assertTrue(delivery.publishCommit(carol, carol.prepareUpdate()));
        delivery.sync("carol", carol);
        assertEquals(List.of("Carol is here"), delivery.sync("alice", alice));
        delivery.send("alice", alice, "after Carol refreshed her keys");

        assertEquals(1, bob.getEpoch());
        assertEquals(List.of("before Carol joined", "Carol is here", "after Carol refreshed her keys"),
                delivery.sync("bob", bob));
        assertEquals(3, bob.getEpoch());
        assertSameEpoch(alice, bob);
        assertSameEpoch(carol, bob);
        assertTrue(delivery.sync("bob", bob).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void oneOrderedCommitWinsWhenTwoMembersCommitFromTheSameEpoch(CipherSuite suite) {
        var delivery = new InMemoryMessaging(suite);
        var alice = delivery.enroll("alice").createGroup();
        var bob = delivery.invite(alice, "alice", delivery.enroll("bob"));
        var carol = delivery.enroll("carol").issueKeyPackage();
        var aliceAdd = alice.prepareAdd(carol.getKeyPackage());
        var bobUpdate = bob.prepareUpdate();

        assertEquals(1, alice.getEpoch());
        assertEquals(1, bob.getEpoch());
        assertTrue(delivery.publishCommit(bob, bobUpdate));
        assertFalse(delivery.publishCommit(alice, aliceAdd));
        delivery.sync("alice", alice);
        delivery.sync("bob", bob);
        assertSameEpoch(alice, bob);
        assertThrows(MlsException.class, () -> bob.applyCommit(aliceAdd.getCommit()));
        assertEquals(List.of("alice", "bob"), bob.getMembers());

        // The losing Welcome was never published. The same unused package is available for a retry.
        var retried = alice.prepareAdd(carol.getKeyPackage());
        assertTrue(delivery.publishCommit(alice, retried));
        delivery.sync("alice", alice);
        delivery.sync("bob", bob);
        var joined = carol.acceptWelcome(alice.getGroupId(), "alice", retried.getWelcome());
        assertSameEpoch(bob, joined);
        delivery.send("carol", joined, "joined on retry");
        assertEquals(List.of("joined on retry"), delivery.sync("bob", bob));
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void missingCommitBlocksTheNextEpochUntilTheDeviceCatchesUp(CipherSuite suite) {
        var delivery = new InMemoryMessaging(suite);
        var alice = delivery.enroll("alice").createGroup();
        var bob = delivery.invite(alice, "alice", delivery.enroll("bob"));
        var update = alice.prepareUpdate();
        assertTrue(delivery.publishCommit(alice, update));
        delivery.sync("alice", alice);

        var later = alice.encrypt(bytes("next epoch"), new byte[0]);
        assertThrows(MlsException.class, () -> bob.decrypt(later));
        delivery.sync("bob", bob);
        assertEquals("next epoch", InMemoryMessaging.text(bob.decrypt(later).getPlaintext()));
    }
}
