package side.scratch.mls;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static side.scratch.mls.InMemoryMessaging.assertSameEpoch;
import static side.scratch.mls.InMemoryMessaging.bytes;

class DeviceReplacementTest {
    @Test
    void lostPhoneCanBeRemovedWhileTheSameUsersLaptopStillReceivesMessages() {
        var delivery = new InMemoryMessaging(CipherSuite.ML_KEM_768_ML_DSA_65);
        var alice = delivery.enroll("alice-phone").createGroup();
        var lostPhone = delivery.invite(alice, "alice-phone", delivery.enroll("bob-old-phone"));
        var laptop = delivery.invite(alice, "alice-phone", delivery.enroll("bob-laptop"));

        assertTrue(delivery.publishCommit(laptop, laptop.prepareRemove("bob-old-phone")));
        delivery.sync("alice-phone", alice);
        delivery.sync("bob-laptop", laptop);
        delivery.sync("bob-old-phone", lostPhone);
        assertFalse(lostPhone.isActive());
        assertSameEpoch(alice, laptop);

        var whileReplacing = alice.encrypt(bytes("still on the laptop"), new byte[0]);
        assertEquals("still on the laptop", InMemoryMessaging.text(laptop.decrypt(whileReplacing).getPlaintext()));

        var newPhone = delivery.invite(laptop, "bob-laptop", delivery.enroll("bob-new-phone"));
        delivery.sync("alice-phone", alice);
        assertSameEpoch(alice, newPhone);
        assertEquals(List.of("alice-phone", "bob-new-phone", "bob-laptop"), alice.getMembers());
        assertThrows(MlsException.class, () -> newPhone.decrypt(whileReplacing));
        delivery.send("bob-new-phone", newPhone, "new phone online");
        assertEquals(List.of("new phone online"), delivery.sync("alice-phone", alice));
    }
}
