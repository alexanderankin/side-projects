package side.scratch.mls;

import lombok.Getter;
import lombok.SneakyThrows;
import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.mls.TreeKEM.LeafNode;
import org.bouncycastle.mls.TreeKEM.LifeTime;
import org.bouncycastle.mls.codec.Capabilities;
import org.bouncycastle.mls.codec.Credential;
import org.bouncycastle.mls.codec.KeyPackage;
import org.bouncycastle.mls.codec.MLSInputStream;
import org.bouncycastle.mls.codec.MLSMessage;
import org.bouncycastle.mls.codec.MLSOutputStream;
import org.bouncycastle.mls.protocol.Group;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Local device identity. Signature keys are separate from the HPKE init and leaf keys.
 */
public final class MlsDevice {
    static final SecureRandom RANDOM = new SecureRandom();

    @Getter
    private final String id;
    @Getter
    private final CipherSuite suite;
    private final byte[] signaturePrivateKey;
    private final byte[] signaturePublicKey;
    private final AuthenticationService authentication;

    public MlsDevice(String id, CipherSuite suite, AuthenticationService authentication) {
        this(id, suite, authentication, null);
    }

    public static MlsDevice restoreIdentity(String id, CipherSuite suite, AuthenticationService authentication,
                                            byte[] privateKey) {
        return new MlsDevice(id, suite, authentication, Objects.requireNonNull(privateKey));
    }

    private MlsDevice(String id, CipherSuite suite, AuthenticationService authentication, byte[] privateKey) {
        this.id = validateDeviceId(id);
        this.suite = Objects.requireNonNull(suite);
        this.authentication = Objects.requireNonNull(authentication);
        synchronized (suite) {
            var engine = suite.engine();
            var signatureKey = privateKey == null ? engine.generateSignatureKeyPair()
                    : engine.deserializeSignaturePrivateKey(privateKey.clone());
            signaturePrivateKey = engine.serializeSignaturePrivateKey(signatureKey.getPrivate());
            signaturePublicKey = engine.serializeSignaturePublicKey(signatureKey.getPublic());
        }
    }

    public static String validateDeviceId(String id) {
        return Credentials.validateId(id);
    }

    /**
     * Export only to private client storage. This key authenticates the device across sessions.
     */
    public byte[] exportSignaturePrivateKey() {
        return signaturePrivateKey.clone();
    }

    public byte[] getSignaturePublicKey() {
        return signaturePublicKey.clone();
    }

    /**
     * Keeps the private init and leaf keys on the device while the KeyPackage can be published.
     */
    @SneakyThrows
    public JoinRequest issueKeyPackage() {
        synchronized (suite) {
            var engine = suite.engine();
            var hpke = engine.getHPKE();
            var initKey = hpke.generatePrivateKey();
            var leafKey = hpke.generatePrivateKey();
            var keyPackage = new KeyPackage(engine, hpke.serializePublicKey(initKey.getPublic()),
                    newLeaf(leafKey), List.of(), signaturePrivateKey);
            return new JoinRequest(suite, authentication, signaturePrivateKey, keyPackage, leafKey,
                    hpke.serializePrivateKey(initKey.getPrivate()), MlsWire.encode(MLSMessage.keyPackage(keyPackage)));
        }
    }

    /**
     * Group IDs are opaque and randomly generated here. An invitation pins the expected ID.
     */
    @SneakyThrows
    public GroupSession createGroup() {
        synchronized (suite) {
            byte[] groupId = new byte[32];
            RANDOM.nextBytes(groupId);
            var engine = suite.engine();
            var leafKey = engine.getHPKE().generatePrivateKey();
            var group = new Group(groupId, engine, leafKey, signaturePrivateKey, newLeaf(leafKey), List.of());
            return new GroupSession(suite, authentication, signaturePrivateKey, group, group.getGroupInfo(false).groupInfo.getGroupContext());
        }
    }

    private LeafNode newLeaf(AsymmetricCipherKeyPair leafKey) throws Exception {
        Instant now = Instant.now();
        MLSOutputStream lifetime = new MLSOutputStream();
        lifetime.write(now.minusSeconds(60).getEpochSecond());
        lifetime.write(now.plusSeconds(7 * 24 * 60 * 60).getEpochSecond());
        return new LeafNode(suite.engine(), suite.engine().getHPKE().serializePublicKey(leafKey.getPublic()),
                signaturePublicKey.clone(), Credential.forBasic(id.getBytes(StandardCharsets.US_ASCII)),
                new Capabilities(), new LifeTime(new MLSInputStream(lifetime.toByteArray())),
                List.of(), signaturePrivateKey);
    }
}
