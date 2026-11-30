package side.scratch.mlsclient;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import side.scratch.mls.CipherSuite;
import side.scratch.mlsserver.FileServerStore;
import side.scratch.mlsserver.InMemoryServerStore;
import side.scratch.mlsserver.MlsHttpServer;
import side.scratch.mlsserver.MlsRelay;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClientServerTest {
    private static final CipherSuite SUITE = CipherSuite.ML_KEM_768_ML_DSA_65;

    @TempDir
    Path directory;

    @Test
    void twoClientsJoinAndReadQueuedMessagesAcrossACommitOverHttp() {
        try (var server = MlsHttpServer.bind(0, new MlsRelay(new InMemoryServerStore()))) {
            var delivery = new HttpDeliveryService(URI.create("http://127.0.0.1:" + server.port()));
            var alice = new MlsClient("alice", SUITE, delivery, new InMemoryClientStore());
            var bob = new MlsClient("bob", SUITE, delivery, new InMemoryClientStore());

            String group = invite(alice, bob);
            alice.send(group, "before update");
            alice.update(group);
            assertThrows(IllegalStateException.class, () -> alice.send(group, "before applying own commit"));
            alice.sync();
            alice.send(group, "after update");

            var received = bob.sync();
            assertEquals(List.of("before update", "after update"), received.stream().map(ClientState.Message::getText).toList());
            received.getFirst().setText("changed outside the client");
            assertEquals(List.of("before update", "after update"), bob.history().stream().map(ClientState.Message::getText).toList());
            assertEquals(List.of("alice", "alice"), bob.history().stream().map(ClientState.Message::getSender).toList());
            assertEquals(List.of(group), bob.groups());
            assertEquals(List.of(), bob.sync());
        }
    }

    @Test
    void relayRestartsWithItsQueueAndClientFileRestoresIdentityAndHistory() throws Exception {
        var relayFile = directory.resolve("relay.json");
        var aliceFile = directory.resolve("alice.json");
        var bobFile = directory.resolve("bob.json");
        int port;
        MlsClient alice;
        MlsClient bob;
        String group;
        try (var server = MlsHttpServer.bind(0, new MlsRelay(new FileServerStore(relayFile)))) {
            port = server.port();
            var delivery = new HttpDeliveryService(URI.create("http://127.0.0.1:" + port));
            alice = new MlsClient("alice", SUITE, delivery, new FileClientStore(aliceFile));
            bob = new MlsClient("bob", SUITE, delivery, new FileClientStore(bobFile));
            group = invite(alice, bob);
            alice.send(group, "queued before relay restart");
        }

        try (var server = MlsHttpServer.bind(port, new MlsRelay(new FileServerStore(relayFile)))) {
            assertEquals(List.of("queued before relay restart"), bob.sync().stream().map(ClientState.Message::getText).toList());
            bob.send(group, "reply after relay restart");
            assertEquals(List.of("reply after relay restart"), alice.sync().stream().map(ClientState.Message::getText).toList());

            var restored = new MlsClient("bob", SUITE,
                    new HttpDeliveryService(URI.create("http://127.0.0.1:" + server.port())), new FileClientStore(bobFile));
            assertEquals(bob.publicKey(), restored.publicKey());
            assertEquals(bob.history(), restored.history());
            assertEquals(List.of(), restored.groups());
            assertEquals(PosixFilePermissions.fromString("rw-------"), Files.getPosixFilePermissions(bobFile));
        }
    }

    private String invite(MlsClient alice, MlsClient bob) {
        alice.trust("bob", bob.publicKey());
        bob.trust("alice", alice.publicKey());
        bob.publishKeyPackage();
        String group = alice.createGroup();
        bob.expectInvitation(group, "alice");
        alice.add(group, "bob");
        alice.sync();
        bob.sync();
        return group;
    }
}
