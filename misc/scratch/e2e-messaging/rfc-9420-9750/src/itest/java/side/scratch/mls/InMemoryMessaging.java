package side.scratch.mls;

import lombok.Data;
import lombok.experimental.Accessors;

import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class InMemoryMessaging {
    private final CipherSuite suite;
    private final Map<String, byte[]> trustedKeys = new HashMap<>();
    private final Map<String, Queue<Delivery>> mailboxes = new HashMap<>();
    private long orderedEpoch;

    InMemoryMessaging(CipherSuite suite) {
        this.suite = suite;
    }

    MlsDevice enroll(String id) {
        var device = new MlsDevice(id, suite, this::isTrusted);
        trustedKeys.put(id, device.getSignaturePublicKey());
        mailboxes.putIfAbsent(id, new ArrayDeque<>());
        return device;
    }

    GroupSession invite(GroupSession inviter, String inviterId, MlsDevice invitee) {
        var request = invitee.issueKeyPackage();
        var prepared = inviter.prepareAdd(request.getKeyPackage());
        assertTrue(publishCommit(inviter, prepared));
        sync(inviterId, inviter);
        return request.acceptWelcome(inviter.getGroupId(), inviterId, prepared.getWelcome());
    }

    boolean publishCommit(GroupSession author, PreparedCommit prepared) {
        if (orderedEpoch != prepared.getBaseEpoch()) {
            return false;
        }

        // Includes the author and anyone being removed. The new member starts at its Welcome.
        for (String recipient : author.getMembers()) {
            mailboxes.get(recipient).add(new Delivery().setCommit(true).setWire(prepared.getCommit()));
        }
        orderedEpoch++;
        return true;
    }

    void send(String sender, GroupSession session, String plaintext) {
        if (session.getEpoch() != orderedEpoch) {
            throw new IllegalStateException("Author must catch up before sending");
        }
        byte[] wire = session.encrypt(bytes(plaintext), new byte[0]);
        for (String recipient : session.getMembers()) {
            if (!sender.equals(recipient)) {
                mailboxes.get(recipient).add(new Delivery().setWire(wire));
            }
        }
    }

    List<String> sync(String deviceId, GroupSession session) {
        var results = new ArrayList<String>();
        var mailbox = mailboxes.get(deviceId);
        while (!mailbox.isEmpty()) {
            var next = mailbox.element();
            if (next.isCommit()) {
                session.applyCommit(next.getWire());
            } else {
                results.add(text(session.decrypt(next.getWire()).getPlaintext()));
            }
            mailbox.remove();
        }
        return results;
    }

    private boolean isTrusted(String id, CipherSuite requestedSuite, byte[] signatureKey) {
        return suite == requestedSuite && Arrays.equals(trustedKeys.get(id), signatureKey);
    }

    static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    static void assertSameEpoch(GroupSession first, GroupSession second) {
        assertArrayEquals(first.getEpochAuthenticator(), second.getEpochAuthenticator());
    }

    @Data
    @Accessors(chain = true)
    private static final class Delivery {
        private boolean commit;
        private byte[] wire;
    }
}
