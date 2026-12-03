package side.scratch.mls;

import org.bouncycastle.mls.crypto.MlsCipherSuite;

public enum CipherSuite {
    X25519_ED25519(MlsCipherSuite.BCMLS_128_DHKEMX25519_AES128GCM_SHA256_Ed25519),
    ML_KEM_768_ML_DSA_65(MlsCipherSuite.BCMLS_192_MLKEM768_AES256GCM_SHA384_MLDSA65),
    ML_KEM_768_X25519_ML_DSA_44(MlsCipherSuite.BCMLS_128_MLKEM768X25519_CHACHA20POLY1305_SHA384_MLDSA44);

    private final MlsCipherSuite engine;

    CipherSuite(MlsCipherSuite engine) {
        this.engine = engine;
    }

    // BC shares mutable digest and AEAD instances across groups using the same suite.
    MlsCipherSuite engine() {
        return engine;
    }
}
