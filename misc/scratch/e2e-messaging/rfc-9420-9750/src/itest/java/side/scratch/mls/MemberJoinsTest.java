package side.scratch.mls;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static side.scratch.mls.InMemoryMessaging.assertSameEpoch;
import static side.scratch.mls.InMemoryMessaging.bytes;
import static side.scratch.mls.InMemoryMessaging.text;

class MemberJoinsTest {
    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void invitedDeviceJoinsAndExchangesMessagesWithoutReceivingGroupHistory(CipherSuite suite) {
        var delivery = new InMemoryMessaging(suite);
        var alice = delivery.enroll("alice-phone").createGroup();
        var history = alice.encrypt(bytes("before Bob joined"), new byte[0]);
        var bob = delivery.invite(alice, "alice-phone", delivery.enroll("bob-phone"));

        assertEquals(List.of("alice-phone", "bob-phone"), bob.getMembers());
        assertEquals(1, bob.getEpoch());
        assertSameEpoch(alice, bob);
        assertThrows(MlsException.class, () -> bob.decrypt(history));

        delivery.send("alice-phone", alice, "hello Bob");
        assertEquals(List.of("hello Bob"), delivery.sync("bob-phone", bob));

        var reply = alice.decrypt(bob.encrypt(bytes("hello Alice"), bytes("text/plain")));
        assertEquals("bob-phone", reply.getSender());
        assertEquals("text/plain", text(reply.getAuthenticatedData()));
        assertEquals("hello Alice", text(reply.getPlaintext()));
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void failedInvitationCheckDoesNotConsumeTheOneTimeKeyPackage(CipherSuite suite) {
        var delivery = new InMemoryMessaging(suite);
        var alice = delivery.enroll("alice").createGroup();
        var bob = delivery.enroll("bob").issueKeyPackage();
        var add = alice.prepareAdd(bob.getKeyPackage());
        assertTrue(delivery.publishCommit(alice, add));
        delivery.sync("alice", alice);

        assertThrows(MlsException.class, () -> bob.acceptWelcome(new byte[32], "alice", add.getWelcome()));
        assertThrows(MlsException.class, () -> bob.acceptWelcome(alice.getGroupId(), "mallory", add.getWelcome()));
        var joined = bob.acceptWelcome(alice.getGroupId(), "alice", add.getWelcome());
        assertSameEpoch(alice, joined);
        assertThrows(MlsException.class, () -> bob.acceptWelcome(alice.getGroupId(), "alice", add.getWelcome()));
    }
}
