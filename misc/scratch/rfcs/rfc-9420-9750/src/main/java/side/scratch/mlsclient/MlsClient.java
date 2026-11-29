package side.scratch.mlsclient;

import lombok.Data;
import side.scratch.mls.CipherSuite;
import side.scratch.mls.GroupSession;
import side.scratch.mls.JoinRequest;
import side.scratch.mls.MlsDevice;
import side.scratch.mlsdelivery.Delivery;
import side.scratch.mlsdelivery.DeliveryEncoding;
import side.scratch.mlsdelivery.DeliveryService;
import side.scratch.mlsdelivery.Publication;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Single-device client. Keep this instance alive while enrolled in active groups.
 */
public final class MlsClient {
    private final ClientStore store;
    private final DeliveryService delivery;
    private final MlsDevice device;
    private final Map<String, GroupSession> groups = new HashMap<>();
    private final Map<String, String> invitations = new HashMap<>();
    private final Set<String> awaitingCommits = new HashSet<>();
    private ClientState state;
    private JoinRequest pendingJoin;
    private Outgoing pendingPublication;
    private boolean unsaved;

    public MlsClient(String id, CipherSuite suite, DeliveryService delivery) {
        this(id, suite, delivery, new InMemoryClientStore());
    }

    public MlsClient(String id, CipherSuite suite, DeliveryService delivery, ClientStore store) {
        this.delivery = delivery;
        this.store = store;
        state = store.load();
        if (state == null) {
            device = new MlsDevice(id, suite, this::isTrusted);
            state = new ClientState(id, suite, DeliveryEncoding.encode(device.exportSignaturePrivateKey()),
                    Map.of(), 0, List.of());
            store.save(state);
        } else {
            if (!state.getDevice().equals(id) || state.getSuite() != suite) {
                throw new IllegalArgumentException("Store belongs to a different device or cipher suite");
            }
            device = MlsDevice.restoreIdentity(id, suite, this::isTrusted, DeliveryEncoding.decode(state.getPrivateKey()));
        }
    }

    public String publicKey() {
        return DeliveryEncoding.encode(device.getSignaturePublicKey());
    }

    public void trust(String other, String publicKey) {
        MlsDevice.validateDeviceId(other);
        String canonical = DeliveryEncoding.encode(DeliveryEncoding.decode(publicKey));
        var trusted = new HashMap<>(state.getTrustedKeys());
        String previous = trusted.putIfAbsent(other, canonical);
        if (previous != null && !previous.equals(canonical)) {
            throw new IllegalArgumentException("A different key is already pinned for " + other);
        }
        var next = new ClientState(state.getDevice(), state.getSuite(), state.getPrivateKey(), trusted,
                state.getCursor(), state.getHistory());
        store.save(next);
        state = next;
        unsaved = false;
    }

    private boolean isTrusted(String id, CipherSuite suite, byte[] key) {
        if (suite != device.getSuite()) {
            return false;
        }
        if (id.equals(device.getId())) {
            return Arrays.equals(device.getSignaturePublicKey(), key);
        }
        return DeliveryEncoding.encode(key).equals(state.getTrustedKeys().get(id));
    }

    public void publishKeyPackage() {
        publishKeyPackage(false);
    }

    public void publishKeyPackage(boolean replace) {
        if (replace || pendingJoin == null) {
            pendingJoin = device.issueKeyPackage();
        }
        delivery.publishKeyPackage(device.getId(), DeliveryEncoding.encode(pendingJoin.getKeyPackage()));
    }

    public void expectInvitation(String group, String inviter) {
        if (!state.getTrustedKeys().containsKey(MlsDevice.validateDeviceId(inviter))) {
            throw new IllegalArgumentException("Pin the inviter's public key first");
        }
        invitations.put(DeliveryEncoding.groupId(group), inviter);
    }

    public String createGroup() {
        GroupSession session = device.createGroup();
        String id = HexFormat.of().formatHex(session.getGroupId());
        delivery.createGroup(id, device.getId());
        groups.put(id, session);
        return id;
    }

    public void add(String group, String other) {
        var session = ready(group);
        if (!state.getTrustedKeys().containsKey(other)) {
            throw new IllegalArgumentException("Pin the invitee's public key first");
        }
        var wire = delivery.takeKeyPackage(other);
        if (wire == null) {
            throw new IllegalStateException("No available KeyPackage for " + other);
        }
        var prepared = session.prepareAdd(other, DeliveryEncoding.decode(wire));
        publish(group, new Publication.Commit(id(), device.getId(), prepared.getBaseEpoch(),
                DeliveryEncoding.encode(prepared.getCommit()), other, null, DeliveryEncoding.encode(prepared.getWelcome())), null);
    }

    public void remove(String group, String other) {
        var prepared = ready(group).prepareRemove(other);
        publish(group, new Publication.Commit(id(), device.getId(), prepared.getBaseEpoch(),
                DeliveryEncoding.encode(prepared.getCommit()), null, other, null), null);
    }

    public void update(String group) {
        var prepared = ready(group).prepareUpdate();
        publish(group, new Publication.Commit(id(), device.getId(), prepared.getBaseEpoch(),
                DeliveryEncoding.encode(prepared.getCommit()), null, null, null), null);
    }

    public void send(String group, String text) {
        GroupSession session = ready(group);
        byte[] wire = session.encrypt(text.getBytes(StandardCharsets.UTF_8), new byte[0]);
        publish(group, new Publication.Application(id(), device.getId(), session.getEpoch(),
                DeliveryEncoding.encode(wire)), new ClientState.Message(group, device.getId(), text));
    }

    private GroupSession ready(String group) {
        if (pendingPublication != null) {
            throw new IllegalStateException("Run sync to retry the pending send");
        }
        if (awaitingCommits.contains(group)) {
            throw new IllegalStateException("Run sync to apply the ordered Commit before sending again");
        }
        GroupSession session = groups.get(DeliveryEncoding.groupId(group));
        if (session == null || !session.isActive()) {
            throw new IllegalArgumentException("Group has no active local session");
        }
        return session;
    }

    private String id() {
        return UUID.randomUUID().toString();
    }

    private void publish(String group, Publication publication, ClientState.Message message) {
        if (publication instanceof Publication.Commit) {
            awaitingCommits.add(group);
        }
        pendingPublication = new Outgoing(group, publication, message);
        if (!flushPublication()) {
            throw new IllegalStateException("Publication lost ordering. Run sync before trying again");
        }
    }

    private boolean flushPublication() {
        if (pendingPublication == null) {
            return true;
        }
        var outgoing = pendingPublication;
        boolean accepted = delivery.publish(outgoing.getGroup(), outgoing.getPublication());
        pendingPublication = null;
        if (accepted && outgoing.getMessage() != null) {
            mark(state.getCursor(), outgoing.getMessage());
        }
        return accepted;
    }

    public List<ClientState.Message> sync() {
        flushPublication();
        savePending();
        var received = new ArrayList<ClientState.Message>();
        for (var page = delivery.poll(device.getId(), state.getCursor()); !page.isEmpty();
             page = delivery.poll(device.getId(), state.getCursor())) {
            for (var entry : page) {
                if (entry.getSequence() <= state.getCursor()) {
                    throw new IllegalStateException("Relay returned an out-of-order cursor");
                }
                var message = apply(entry);
                mark(entry.getSequence(), message);
                if (message != null) {
                    received.add(message);
                }
            }
        }
        return List.copyOf(received);
    }

    private ClientState.Message apply(Delivery entry) {
        String id = entry.getGroupId();
        if (entry.getKind() == Delivery.Kind.WELCOME) {
            String inviter = invitations.get(id);
            if (inviter == null) {
                return null;
            }
            if (pendingJoin == null) {
                throw new IllegalStateException("Publish a KeyPackage before joining " + id);
            }
            var session = pendingJoin.acceptWelcome(HexFormat.of().parseHex(id), inviter, DeliveryEncoding.decode(entry.getWire()));
            pendingJoin = null;
            invitations.remove(id);
            groups.put(id, session);
            return null;
        }
        var session = groups.get(id);
        if (session == null || !session.isActive()) {
            return null;
        }
        byte[] wire = DeliveryEncoding.decode(entry.getWire());
        if (entry.getKind() == Delivery.Kind.COMMIT) {
            session.applyCommit(wire);
            awaitingCommits.remove(id);
            return null;
        }
        var opened = session.decrypt(wire);
        return new ClientState.Message(id, opened.getSender(), new String(opened.getPlaintext(), StandardCharsets.UTF_8));
    }

    private void mark(long cursor, ClientState.Message message) {
        var history = new ArrayList<>(state.getHistory());
        if (message != null) {
            history.add(message);
        }
        state = new ClientState(state.getDevice(), state.getSuite(), state.getPrivateKey(),
                state.getTrustedKeys(), cursor, history);
        unsaved = true;
        savePending();
    }

    private void savePending() {
        if (unsaved) {
            store.save(state);
            unsaved = false;
        }
    }

    public List<ClientState.Message> history() {
        return state.getHistory();
    }

    public List<String> groups() {
        return groups.entrySet().stream().filter(entry -> entry.getValue().isActive()).map(Map.Entry::getKey).sorted().toList();
    }

    @Data
    private static final class Outgoing {
        private final String group;
        private final Publication publication;
        private final ClientState.Message message;
    }
}
