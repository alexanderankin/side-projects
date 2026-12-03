package side.scratch.signal.kvska;

import lombok.SneakyThrows;

import javax.crypto.KEM;
import javax.crypto.SecretKey;
import java.security.KeyPairGenerator;
import java.util.Arrays;

class KemDemo {
    @SneakyThrows
    static void main() {
        var generator = KeyPairGenerator.getInstance("ML-KEM-1024");

        var bob = generator.generateKeyPair();

        // Alice
        var aliceKem = KEM.getInstance("ML-KEM");
        var encapsulator = aliceKem.newEncapsulator(bob.getPublic());
        var encapsulated = encapsulator.encapsulate();

        SecretKey aliceSecret = encapsulated.key();
        byte[] ciphertext = encapsulated.encapsulation();

        // Bob
        var bobKem = KEM.getInstance("ML-KEM");
        var decapsulator = bobKem.newDecapsulator(bob.getPrivate());

        SecretKey bobSecret = decapsulator.decapsulate(ciphertext);

        System.out.println(Arrays.equals(
                aliceSecret.getEncoded(),
                bobSecret.getEncoded()
        ));
    }
}
