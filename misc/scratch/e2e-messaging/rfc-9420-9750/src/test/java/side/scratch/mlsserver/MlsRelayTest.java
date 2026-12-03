package side.scratch.mlsserver;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import side.scratch.mlsdelivery.Delivery;
import side.scratch.mlsdelivery.Publication;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MlsRelayTest {
    private static final String GROUP = "0".repeat(64);
    private static final String WIRE = "AQ==";

    @TempDir
    Path directory;

    @Test
    void aReopenedStoreRemembersTakenPackagesAndRejectsRepublishingThem() {
        var file = directory.resolve("relay.json");
        var relay = new MlsRelay(new FileServerStore(file));
        relay.publishKeyPackage("bob", WIRE);
        assertEquals(WIRE, relay.takeKeyPackage("bob"));
        assertNull(relay.takeKeyPackage("bob"));

        var reopened = new MlsRelay(new FileServerStore(file));
        reopened.publishKeyPackage("bob", "Ag==");
        reopened.publishKeyPackage("bob", WIRE);
        assertEquals("Ag==", reopened.takeKeyPackage("bob"));
        assertNull(reopened.takeKeyPackage("bob"));
    }

    @Test
    void oneCommitWinsAndExactRetriesDoNotDuplicateTheWelcome() {
        var relay = new MlsRelay(new InMemoryServerStore());
        relay.createGroup(GROUP, "alice");
        var first = new Publication.Commit().setId(id()).setSender("alice").setWire(WIRE).setAdded("bob").setWelcome(WIRE);
        var conflict = new Publication.Commit().setId(id()).setSender("alice").setWire(WIRE).setAdded("carol").setWelcome(WIRE);

        var retry = first.toBuilder().build();
        assertTrue(relay.publish(GROUP, first));
        first.setAdded("carol");
        assertTrue(relay.publish(GROUP, retry));
        assertFalse(relay.publish(GROUP, conflict));
        assertFalse(relay.publish(GROUP, new Publication.Application().setId(id()).setSender("alice").setWire(WIRE)));
        assertTrue(relay.publish(GROUP, new Publication.Application().setId(id()).setSender("alice").setEpoch(1).setWire(WIRE)));

        assertEquals(List.of(Delivery.Kind.COMMIT), relay.poll("alice", 0).stream().map(Delivery::getKind).toList());
        var bob = relay.poll("bob", 0);
        assertEquals(List.of(Delivery.Kind.WELCOME, Delivery.Kind.APPLICATION), bob.stream().map(Delivery::getKind).toList());
        assertEquals(bob.subList(1, 2), relay.poll("bob", bob.getFirst().getSequence()));
        bob.getFirst().setWire("Ag==");
        assertEquals(WIRE, relay.poll("bob", 0).getFirst().getWire());
        assertEquals(List.of(), relay.poll("carol", 0));
    }

    private String id() {
        return UUID.randomUUID().toString();
    }
}
