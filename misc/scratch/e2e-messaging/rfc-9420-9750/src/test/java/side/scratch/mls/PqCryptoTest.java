package side.scratch.mls;

import org.bouncycastle.crypto.InvalidCipherTextException;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.crypto.KEM;
import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PqCryptoTest {
    @Test
    void mlKemEncapsulationTransmitsCiphertextAndBothSidesComputeTheSameSecret() throws Exception {
        var bc = new BouncyCastleProvider();
        var recipient = KeyPairGenerator.getInstance("ML-KEM-768", bc).generateKeyPair();
        var kem = KEM.getInstance("ML-KEM-768", bc);

        var sent = kem.newEncapsulator(recipient.getPublic()).encapsulate();
        var received = kem.newDecapsulator(recipient.getPrivate()).decapsulate(sent.encapsulation());

        assertEquals(1088, sent.encapsulation().length);
        assertEquals(32, received.getEncoded().length);
        assertArrayEquals(sent.key().getEncoded(), received.getEncoded());

        // A corrupted fixed-length encapsulation yields a different secret. HPKE checks it with AEAD.
        byte[] corrupted = sent.encapsulation();
        corrupted[0] ^= 1;
        var implicitRejection = kem.newDecapsulator(recipient.getPrivate()).decapsulate(corrupted);
        assertFalse(Arrays.equals(sent.key().getEncoded(), implicitRejection.getEncoded()));
    }

    @ParameterizedTest
    @EnumSource(value = CipherSuite.class, names = {"ML_KEM_768_ML_DSA_65", "ML_KEM_768_X25519_ML_DSA_44"})
    void mlsMlDsaSignatureBindsTheKeyLabelAndPayload(CipherSuite suite) throws Exception {
        synchronized (suite) {
            var engine = suite.engine();
            var signer = engine.generateSignatureKeyPair();
            var other = engine.generateSignatureKeyPair();
            byte[] privateKey = engine.serializeSignaturePrivateKey(signer.getPrivate());
            byte[] publicKey = engine.serializeSignaturePublicKey(signer.getPublic());
            byte[] otherPublicKey = engine.serializeSignaturePublicKey(other.getPublic());
            byte[] content = bytes("encoded KeyPackageTBS");
            byte[] signed = engine.signWithLabel(privateKey, "KeyPackageTBS", content);

            assertTrue(engine.verifyWithLabel(publicKey, "KeyPackageTBS", content, signed));
            assertFalse(engine.verifyWithLabel(publicKey, "LeafNodeTBS", content, signed));
            assertFalse(engine.verifyWithLabel(otherPublicKey, "KeyPackageTBS", content, signed));
            assertFalse(engine.verifyWithLabel(publicKey, "KeyPackageTBS", bytes("changed payload"), signed));
        }
    }

    @ParameterizedTest
    @EnumSource(CipherSuite.class)
    void hpkeWelcomeEncryptionBindsRecipientLabelAndContext(CipherSuite suite) throws Exception {
        synchronized (suite) {
            var engine = suite.engine();
            var hpke = engine.getHPKE();
            var recipient = hpke.generatePrivateKey();
            var other = hpke.generatePrivateKey();
            byte[] publicKey = hpke.serializePublicKey(recipient.getPublic());
            byte[] privateKey = hpke.serializePrivateKey(recipient.getPrivate());
            byte[] otherPrivateKey = hpke.serializePrivateKey(other.getPrivate());
            byte[] context = bytes("encrypted GroupInfo");
            byte[] secrets = bytes("encoded GroupSecrets");

            byte[][] sealed = engine.encryptWithLabel(publicKey, "Welcome", context, secrets);
            byte[] ciphertext = sealed[0];
            byte[] kemOutput = sealed[1];

            assertArrayEquals(secrets, engine.decryptWithLabel(privateKey, "Welcome", context, kemOutput, ciphertext));
            assertThrows(InvalidCipherTextException.class,
                    () -> engine.decryptWithLabel(otherPrivateKey, "Welcome", context, kemOutput, ciphertext));
            assertThrows(InvalidCipherTextException.class,
                    () -> engine.decryptWithLabel(privateKey, "UpdatePathNode", context, kemOutput, ciphertext));
            assertThrows(InvalidCipherTextException.class,
                    () -> engine.decryptWithLabel(privateKey, "Welcome", bytes("different GroupInfo"), kemOutput, ciphertext));
        }
    }

    private byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
