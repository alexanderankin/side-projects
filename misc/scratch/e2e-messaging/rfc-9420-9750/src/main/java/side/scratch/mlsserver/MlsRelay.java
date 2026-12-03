package side.scratch.mlsserver;

import lombok.SneakyThrows;
import side.scratch.mls.MlsDevice;
import side.scratch.mlsdelivery.Delivery;
import side.scratch.mlsdelivery.DeliveryEncoding;
import side.scratch.mlsdelivery.DeliveryService;
import side.scratch.mlsdelivery.Publication;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One relay owns a store. Membership here routes deliveries. Clients verify MLS membership.
 */
public final class MlsRelay implements DeliveryService {
    private final ServerStore store;
    private ServerState state;

    public MlsRelay(ServerStore store) {
        this.store = store;
        state = store.load();
    }

    @Override
    public synchronized void createGroup(String groupId, String creator) {
        DeliveryEncoding.groupId(groupId);
        MlsDevice.validateDeviceId(creator);
        var existing = state.getGroups().get(groupId);
        if (existing != null) {
            if (!existing.getCreator().equals(creator)) {
                throw new IllegalArgumentException("Group ID is already registered");
            }
            return;
        }
        var groups = new HashMap<>(state.getGroups());
        groups.put(groupId, new ServerState.Group().setCreator(creator).setMembers(Set.of(creator)));
        save(state.toBuilder().groups(Map.copyOf(groups)).build());
    }

    @Override
    public synchronized void publishKeyPackage(String device, String wire) {
        MlsDevice.validateDeviceId(device);
        byte[] decoded = DeliveryEncoding.decode(wire);
        var previous = state.getPackages().get(device);
        var spent = previous == null ? Set.<String>of() : previous.getSpent();
        if (!spent.contains(fingerprint(decoded))) {
            savePackage(device, new ServerState.KeyPackage().setWire(DeliveryEncoding.encode(decoded)).setSpent(spent));
        }
    }

    @Override
    public synchronized String takeKeyPackage(String device) {
        MlsDevice.validateDeviceId(device);
        var keyPackage = state.getPackages().get(device);
        if (keyPackage == null || keyPackage.getWire() == null) {
            return null;
        }
        var spent = new HashSet<>(keyPackage.getSpent());
        spent.add(fingerprint(DeliveryEncoding.decode(keyPackage.getWire())));
        savePackage(device, new ServerState.KeyPackage().setSpent(spent));
        return keyPackage.getWire();
    }

    @SneakyThrows
    private String fingerprint(byte[] wire) {
        return DeliveryEncoding.encode(MessageDigest.getInstance("SHA-256").digest(wire));
    }

    private void savePackage(String device, ServerState.KeyPackage keyPackage) {
        var packages = new HashMap<>(state.getPackages());
        packages.put(device, keyPackage);
        save(state.toBuilder().packages(Map.copyOf(packages)).build());
    }

    @Override
    public synchronized boolean publish(String groupId, Publication publication) {
        DeliveryEncoding.groupId(groupId);
        MlsDevice.validateDeviceId(publication.getSender());
        if (publication.getId() == null) {
            throw new IllegalArgumentException("Publication ID is required");
        }
        String id = UUID.fromString(publication.getId()).toString();
        var previous = state.getAccepted().get(id);
        if (previous != null) {
            return previous.equals(new ServerState.Accepted().setGroupId(groupId).setPublication(publication));
        }
        var group = state.getGroups().get(groupId);
        if (group == null ||
                group.getEpoch() != publication.getEpoch() ||
                !group.getMembers().contains(publication.getSender())) {
            return false;
        }
        DeliveryEncoding.decode(publication.getWire());
        var groups = new HashMap<>(state.getGroups());
        var mailbox = new ArrayList<>(state.getMailbox());
        Publication acceptedPublication = switch (publication) {
            case Publication.Application app -> {
                for (String member : group.getMembers()) {
                    if (!member.equals(app.getSender())) {
                        deliver(mailbox, member, groupId, app.getSender(), Delivery.Kind.APPLICATION, app.getWire());
                    }
                }
                yield app.toBuilder().build();
            }
            case Publication.Commit commit -> {
                var next = applyChange(group, commit);
                for (String member : group.getMembers()) {
                    deliver(mailbox, member, groupId, commit.getSender(), Delivery.Kind.COMMIT, commit.getWire());
                }
                if (commit.getAdded() != null) {
                    deliver(mailbox, commit.getAdded(), groupId, commit.getSender(), Delivery.Kind.WELCOME, commit.getWelcome());
                }
                groups.put(groupId, next);
                yield commit.toBuilder().build();
            }
        };
        var accepted = new HashMap<>(state.getAccepted());
        accepted.put(id, new ServerState.Accepted().setGroupId(groupId).setPublication(acceptedPublication));
        save(state.toBuilder().groups(Map.copyOf(groups)).mailbox(List.copyOf(mailbox)).accepted(Map.copyOf(accepted)).build());
        return true;
    }

    private ServerState.Group applyChange(ServerState.Group group, Publication.Commit commit) {
        var members = new HashSet<>(group.getMembers());
        if ((commit.getAdded() == null) != (commit.getWelcome() == null)
                || (commit.getAdded() != null && commit.getRemoved() != null)) {
            throw new IllegalArgumentException("Invalid delivery roster change");
        }
        if (commit.getAdded() != null) {
            if (!members.add(MlsDevice.validateDeviceId(commit.getAdded()))) {
                throw new IllegalArgumentException("Device is already routed to this group");
            }
            DeliveryEncoding.decode(commit.getWelcome());
        }
        if (commit.getRemoved() != null
                && (commit.getRemoved().equals(commit.getSender()) || !members.remove(commit.getRemoved()))) {
            throw new IllegalArgumentException("Invalid removal target");
        }
        return new ServerState.Group().setCreator(group.getCreator()).setEpoch(group.getEpoch() + 1).setMembers(members);
    }

    private void deliver(List<ServerState.Mail> mailbox, String recipient, String groupId, String sender,
                         Delivery.Kind kind, String wire) {
        var delivery = new Delivery().setSequence(mailbox.size() + 1L).setGroupId(groupId)
                .setSender(sender).setKind(kind).setWire(wire);
        mailbox.add(new ServerState.Mail().setRecipient(recipient).setDelivery(delivery));
    }

    @Override
    public synchronized List<Delivery> poll(String device, long after) {
        MlsDevice.validateDeviceId(device);
        if (after < 0) {
            throw new IllegalArgumentException("Invalid delivery cursor");
        }
        return state.getMailbox().stream()
                .skip(after)
                .filter(mail -> mail.getRecipient().equals(device))
                .map(ServerState.Mail::getDelivery)
                .limit(16)
                .map(delivery -> delivery.toBuilder().build())
                .toList();
    }

    private void save(ServerState next) {
        store.save(next);
        state = next;
    }
}
