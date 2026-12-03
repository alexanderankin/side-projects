package side.scratch.signal.kvska;

import lombok.SneakyThrows;

import javax.crypto.KeyAgreement;
import java.security.KeyPairGenerator;
import java.util.Arrays;

class KeyAgreementDemo {
    @SneakyThrows
    static void main() {
        var generator = KeyPairGenerator.getInstance("X25519");

        var alice = generator.generateKeyPair();
        var bob = generator.generateKeyPair();

        // Alice
        var aliceAgreement = KeyAgreement.getInstance("X25519");
        aliceAgreement.init(alice.getPrivate());
        aliceAgreement.doPhase(bob.getPublic(), true);

        byte[] aliceSecret = aliceAgreement.generateSecret();

        // Bob
        var bobAgreement = KeyAgreement.getInstance("X25519");
        bobAgreement.init(bob.getPrivate());
        bobAgreement.doPhase(alice.getPublic(), true);

        byte[] bobSecret = bobAgreement.generateSecret();

        System.out.println(Arrays.equals(aliceSecret, bobSecret));
        // true

    }
}
