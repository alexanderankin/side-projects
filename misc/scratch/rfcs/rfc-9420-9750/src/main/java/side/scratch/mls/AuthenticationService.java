package side.scratch.mls;

/**
 * Trusted credential bindings, supplied by the application. Use a local snapshot of the directory.
 */
@FunctionalInterface
public interface AuthenticationService {
    boolean isTrusted(String deviceId, CipherSuite suite, byte[] signaturePublicKey);
}
