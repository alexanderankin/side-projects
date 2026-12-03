package side.scratch.mls;

import org.bouncycastle.mls.TreeKEM.LeafNode;
import org.bouncycastle.mls.codec.CredentialType;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

final class Credentials {
    private static final Pattern DEVICE_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    private Credentials() {
    }

    static String validateId(String id) {
        if (id == null || !DEVICE_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Expected an ASCII device ID of 1 to 64 characters");
        }
        return id;
    }

    static String deviceId(LeafNode leaf) {
        if (leaf.getCredentialType() != CredentialType.basic) {
            throw new MlsException("Expected a basic MLS credential");
        }
        String id = new String(leaf.getCredential().getIdentity(), StandardCharsets.US_ASCII);
        if (!DEVICE_ID.matcher(id).matches()) {
            throw new MlsException("Invalid MLS device credential");
        }
        return id;
    }

    static String requireTrusted(LeafNode leaf, CipherSuite suite, AuthenticationService authentication) {
        String id = deviceId(leaf);
        if (!authentication.isTrusted(id, suite, leaf.getSignatureKey().clone())) {
            throw new MlsException("Untrusted signature key for device " + id);
        }
        return id;
    }
}
