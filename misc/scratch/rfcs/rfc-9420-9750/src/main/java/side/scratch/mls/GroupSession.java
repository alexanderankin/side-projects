package side.scratch.mls;

import lombok.Getter;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.bouncycastle.mls.TreeKEM.LeafIndex;
import org.bouncycastle.mls.TreeKEM.LeafNode;
import org.bouncycastle.mls.TreeKEM.LeafNodeSource;
import org.bouncycastle.mls.codec.AuthenticatedContent;
import org.bouncycastle.mls.codec.ContentType;
import org.bouncycastle.mls.codec.FramedContent;
import org.bouncycastle.mls.codec.GroupContext;
import org.bouncycastle.mls.codec.MLSMessage;
import org.bouncycastle.mls.codec.PrivateMessage;
import org.bouncycastle.mls.codec.Proposal;
import org.bouncycastle.mls.codec.ProposalOrRefType;
import org.bouncycastle.mls.codec.Sender;
import org.bouncycastle.mls.codec.SenderType;
import org.bouncycastle.mls.codec.WireFormat;
import org.bouncycastle.mls.crypto.Secret;
import org.bouncycastle.mls.protocol.Group;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One device's live state for one group. The application transports the encoded MLS messages.
 */
@Slf4j
public final class GroupSession {
    private static final Group.CommitParameters MEMBER_COMMIT = new Group.CommitParameters(Group.NORMAL_COMMIT_PARAMS);
    private static final int MAX_APPLICATION_BYTES = 64 * 1024;

    @Getter
    private final CipherSuite suite;
    private final byte[] groupId;
    private final AuthenticationService authentication;
    private final byte[] signaturePrivateKey;
    private Epoch current;
    private Group stagedGroup;
    private byte[] stagedCommit;

    GroupSession(CipherSuite suite, AuthenticationService authentication, byte[] signaturePrivateKey,
                 Group group, GroupContext context) throws Exception {
        this.suite = suite;
        this.authentication = authentication;
        this.signaturePrivateKey = signaturePrivateKey;
        this.groupId = group.getGroupID().clone();
        current = new Epoch(group, context);
    }

    public byte[] getGroupId() {
        return groupId.clone();
    }

    public boolean isActive() {
        synchronized (suite) {
            return current != null;
        }
    }

    public long getEpoch() {
        synchronized (suite) {
            return activeEpoch().group.getEpoch();
        }
    }

    public List<String> getMembers() {
        synchronized (suite) {
            return List.copyOf(activeEpoch().members.keySet());
        }
    }

    /**
     * Compare through an authenticated channel to check that two members see the same epoch.
     */
    public byte[] getEpochAuthenticator() {
        synchronized (suite) {
            return activeEpoch().group.getEpochAuthenticator().clone();
        }
    }

    public PreparedCommit prepareAdd(byte[] keyPackageWire) {
        return prepareAdd(null, keyPackageWire);
    }

    @SneakyThrows
    public PreparedCommit prepareAdd(String expectedDevice, byte[] keyPackageWire) {
        synchronized (suite) {
            var epoch = activeEpoch();
            var keyPackage = MlsWire.decode(keyPackageWire, WireFormat.mls_key_package).keyPackage;
            if (keyPackage.getSuite() != suite.engine()) {
                throw new MlsException("KeyPackage uses a different cipher suite");
            }
            String device = Credentials.requireTrusted(keyPackage.getLeafNode(), suite, authentication);
            if (expectedDevice != null && !expectedDevice.equals(device)) {
                throw new MlsException("KeyPackage belongs to another device");
            }
            if (epoch.members.containsKey(device)) {
                throw new MlsException("Device is already a member");
            }
            return stage(epoch, List.of(Proposal.add(keyPackage)), true);
        }
    }

    public PreparedCommit prepareRemove(String deviceId) {
        synchronized (suite) {
            var epoch = activeEpoch();
            var target = epoch.members.get(deviceId);
            if (target == null || target.equals(epoch.group.getIndex())) {
                throw new MlsException("Remove requires a different current member");
            }
            return stage(epoch, List.of(Proposal.remove(target)), false);
        }
    }

    /**
     * An empty Commit still carries an UpdatePath and introduces fresh entropy.
     */
    public PreparedCommit prepareUpdate() {
        synchronized (suite) {
            return stage(activeEpoch(), List.of(), false);
        }
    }

    private PreparedCommit stage(Epoch epoch, List<Proposal> proposals, boolean hasJoiner) {
        if (stagedCommit != null) {
            throw new MlsException("A Commit is already awaiting delivery order");
        }
        try {
            byte[] leafSecret = new byte[suite.engine().getKDF().getHashLength()];
            MlsDevice.RANDOM.nextBytes(leafSecret);
            var options = new Group.CommitOptions(proposals, true, true, null);
            var result = epoch.group.commit(new Secret(leafSecret), options, new Group.MessageOptions(), MEMBER_COMMIT);
            byte[] welcome = null;
            if (hasJoiner) {
                var message = new MLSMessage(WireFormat.mls_welcome);
                message.welcome = result.message.welcome;
                welcome = MlsWire.encode(message);
            }
            byte[] commit = MlsWire.encode(result.message);
            stagedGroup = result.group;
            stagedCommit = commit;
            return new PreparedCommit().setBaseEpoch(epoch.group.getEpoch()).setCommit(commit).setWelcome(welcome);
        } catch (Exception e) {
            throw new MlsException("Commit preparation failed", e);
        }
    }

    /**
     * Feed the winning Commit back to the author as well as to the other devices.
     */
    public void applyCommit(byte[] wire) {
        synchronized (suite) {
            var epoch = activeEpoch();
            var message = MlsWire.decode(wire, WireFormat.mls_public_message);
            requireMessage(message, epoch, ContentType.COMMIT);
            try {
                var auth = message.publicMessage.unprotect(suite.engine(), epoch.group.getKeySchedule().membershipKey,
                        epoch.context);
                var sender = verifySender(epoch, auth);
                boolean removed = validateCommit(epoch, auth.getContent(), sender);
                if (removed) {
                    // The old epoch can authenticate the Remove. The removed leaf cannot confirm the new epoch.
                    current = null;
                } else {
                    boolean ownCommit = Arrays.equals(wire, stagedCommit);
                    Group next = epoch.group.handle(auth, ownCommit ? stagedGroup : null, MEMBER_COMMIT);
                    current = new Epoch(next, next.getGroupInfo(false).groupInfo.getGroupContext());
                }
                stagedGroup = null;
                stagedCommit = null;
                log.debug("Applied MLS Commit from epoch {} (local member removed: {})", message.getEpoch(), removed);
            } catch (MlsException e) {
                throw e;
            } catch (Exception e) {
                throw new MlsException("Commit verification failed", e);
            }
        }
    }

    @SneakyThrows
    public byte[] encrypt(byte[] plaintext, byte[] authenticatedData) {
        Objects.requireNonNull(plaintext);
        Objects.requireNonNull(authenticatedData);
        if (plaintext.length > MAX_APPLICATION_BYTES || authenticatedData.length > MAX_APPLICATION_BYTES) {
            throw new IllegalArgumentException("MLS application data is too large");
        }
        synchronized (suite) {
            var epoch = activeEpoch();
            var group = epoch.group;
            var content = FramedContent.application(groupId, group.getEpoch(), Sender.forMember(group.getIndex()),
                    authenticatedData, plaintext);
            var auth = AuthenticatedContent.sign(WireFormat.mls_private_message, content, suite.engine(),
                    signaturePrivateKey, epoch.encodedContext);
            var message = new MLSMessage(WireFormat.mls_private_message);
            message.privateMessage = PrivateMessage.protect(auth, suite.engine(), epoch.keys,
                    group.getKeySchedule().senderDataSecret.value(), 0, MlsDevice.RANDOM);
            return MlsWire.encode(message);
        }
    }

    public ReceivedMessage decrypt(byte[] wire) {
        synchronized (suite) {
            var epoch = activeEpoch();
            var message = MlsWire.decode(wire, WireFormat.mls_private_message);
            requireMessage(message, epoch, ContentType.APPLICATION);
            try {
                var auth = message.privateMessage.unprotect(suite.engine(), epoch.keys,
                        epoch.group.getKeySchedule().senderDataSecret.value());
                var sender = verifySender(epoch, auth);
                var content = auth.getContent();
                epoch.keys.consumeReceived(content.getSender().getSender());
                return new ReceivedMessage().setSender(Credentials.deviceId(sender))
                        .setAuthenticatedData(content.getAuthenticated_data()).setPlaintext(content.getContentBytes());
            } catch (MlsException e) {
                throw e;
            } catch (Exception e) {
                throw new MlsException("Application message verification failed", e);
            }
        }
    }

    private Epoch activeEpoch() {
        if (current == null) {
            throw new MlsException("Local device was removed");
        }
        return current;
    }

    private void requireMessage(MLSMessage message, Epoch epoch, ContentType type) {
        if (message.getEpoch() != epoch.group.getEpoch() || message.getContentType() != type) {
            throw new MlsException("Unexpected MLS epoch or content type");
        }
    }

    private LeafNode verifySender(Epoch epoch, AuthenticatedContent auth) throws Exception {
        if (auth == null || !Arrays.equals(groupId, auth.getContent().getGroupID())
                || auth.getContent().getSender().getSenderType() != SenderType.MEMBER) {
            throw new MlsException("Expected a member message for this group");
        }
        LeafIndex index = auth.getContent().getSender().getSender();
        var leaf = epoch.group.getTree().getLeafNode(index);
        if (leaf == null || !auth.verify(suite.engine(), leaf.getSignatureKey(), epoch.encodedContext)) {
            throw new MlsException("Member signature verification failed");
        }
        return leaf;
    }

    private boolean validateCommit(Epoch epoch, FramedContent content, LeafNode sender) throws Exception {
        var commit = content.getCommit();
        var path = commit.getUpdatePath();
        if (path == null || commit.getProposals().size() > 1) {
            throw new MlsException("Expected a Commit with an UpdatePath and at most one inline proposal");
        }
        var updated = path.getLeafNode();
        LeafIndex author = content.getSender().getSender();
        if (updated.getSource() != LeafNodeSource.COMMIT
                || !Credentials.deviceId(sender).equals(Credentials.deviceId(updated))
                || !Arrays.equals(sender.getSignatureKey(), updated.getSignatureKey())
                || !updated.verify(suite.engine(), updated.toBeSigned(groupId, author.value()))) {
            throw new MlsException("Invalid UpdatePath leaf for the member");
        }
        if (commit.getProposals().isEmpty()) {
            return false;
        }
        var entry = commit.getProposals().getFirst();
        if (entry.getType() != ProposalOrRefType.PROPOSAL) {
            throw new MlsException("Expected an inline MLS proposal");
        }
        var proposal = entry.getProposal();
        return switch (proposal.getProposalType()) {
            case ADD -> {
                var packageSuite = proposal.getAdd().keyPackage.getSuite();
                var leaf = proposal.getAdd().keyPackage.getLeafNode();
                if (packageSuite != suite.engine()
                        || epoch.members.containsKey(Credentials.requireTrusted(leaf, suite, authentication))) {
                    throw new MlsException("Invalid Add for this group");
                }
                yield false;
            }
            case REMOVE -> {
                LeafIndex target = proposal.getRemove().removed;
                if (target.equals(author) || !epoch.members.containsValue(target)) {
                    throw new MlsException("Invalid Remove target");
                }
                yield target.equals(epoch.group.getIndex());
            }
            default -> throw new MlsException("Unsupported MLS proposal in Commit");
        };
    }

    private final class Epoch {
        private final Group group;
        private final GroupContext context;
        private final byte[] encodedContext;
        private final ApplicationKeys keys;
        private final Map<String, LeafIndex> members = new LinkedHashMap<>();

        private Epoch(Group group, GroupContext context) throws Exception {
            this.group = group;
            this.context = context;
            encodedContext = MlsWire.encode(context);
            keys = new ApplicationKeys(group);
            var tree = group.getTree();
            for (int i = 0; i < tree.getSize().leafCount(); i++) {
                var index = new LeafIndex(i);
                var leaf = tree.getLeafNode(index);
                if (leaf != null) {
                    String id = Credentials.requireTrusted(leaf, suite, authentication);
                    if (members.putIfAbsent(id, index) != null) {
                        throw new MlsException("Duplicate device credential in ratchet tree");
                    }
                }
            }
        }
    }
}
