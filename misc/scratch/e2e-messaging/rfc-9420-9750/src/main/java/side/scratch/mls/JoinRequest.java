package side.scratch.mls;

import org.bouncycastle.crypto.AsymmetricCipherKeyPair;
import org.bouncycastle.mls.codec.KeyPackage;
import org.bouncycastle.mls.codec.WireFormat;
import org.bouncycastle.mls.protocol.Group;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

public final class JoinRequest {
    private final CipherSuite suite;
    private final AuthenticationService authentication;
    private final byte[] signaturePrivateKey;
    private final KeyPackage keyPackage;
    private AsymmetricCipherKeyPair leafKey;
    private final byte[] initPrivateKey;
    private final byte[] publishedKeyPackage;

    JoinRequest(CipherSuite suite, AuthenticationService authentication, byte[] signaturePrivateKey,
                KeyPackage keyPackage, AsymmetricCipherKeyPair leafKey, byte[] initPrivateKey,
                byte[] publishedKeyPackage) {
        this.suite = suite;
        this.authentication = authentication;
        this.signaturePrivateKey = signaturePrivateKey;
        this.keyPackage = keyPackage;
        this.leafKey = leafKey;
        this.initPrivateKey = initPrivateKey;
        this.publishedKeyPackage = publishedKeyPackage;
    }

    public byte[] getKeyPackage() {
        return publishedKeyPackage.clone();
    }

    /**
     * Pass the group and inviter from a trusted invitation. Successful use consumes this request.
     */
    public GroupSession acceptWelcome(byte[] expectedGroupId, String expectedInviter, byte[] wire) {
        Credentials.validateId(expectedInviter);
        synchronized (suite) {
            if (leafKey == null) {
                throw new MlsException("KeyPackage already used");
            }
            var welcome = MlsWire.decode(wire, WireFormat.mls_welcome).welcome;
            if (welcome.getSuite() != suite.engine()) {
                throw new MlsException("Unexpected Welcome cipher suite");
            }
            try {
                // Group verifies the tree, GroupInfo signature, and confirmation tag.
                int recipient = welcome.find(keyPackage);
                if (recipient < 0) {
                    throw new MlsException("Welcome targets a different KeyPackage");
                }
                var secrets = welcome.decryptSecrets(recipient, initPrivateKey);
                var info = welcome.decrypt(secrets.joiner_secret, List.of());
                var group = new Group(initPrivateKey, leafKey, signaturePrivateKey, keyPackage,
                        welcome, null, Map.of(), Map.of());
                var signer = group.getTree().getLeafNode(info.getSigner());
                if (!Arrays.equals(expectedGroupId, group.getGroupID())
                        || !expectedInviter.equals(Credentials.deviceId(signer))) {
                    throw new MlsException("Welcome does not match the invitation");
                }

                GroupSession session = new GroupSession(suite, authentication, signaturePrivateKey, group, info.getGroupContext());
                Arrays.fill(initPrivateKey, (byte) 0);
                leafKey = null;
                return session;
            } catch (MlsException e) {
                throw e;
            } catch (Exception e) {
                throw new MlsException("Welcome verification failed", e);
            }
        }
    }
}
