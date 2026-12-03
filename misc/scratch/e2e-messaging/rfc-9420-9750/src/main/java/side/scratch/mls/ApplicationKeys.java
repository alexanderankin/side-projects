package side.scratch.mls;

import org.bouncycastle.mls.GroupKeySet;
import org.bouncycastle.mls.KeyGeneration;
import org.bouncycastle.mls.TreeKEM.LeafIndex;
import org.bouncycastle.mls.codec.ContentType;
import org.bouncycastle.mls.crypto.Secret;
import org.bouncycastle.mls.protocol.Group;

import java.io.IOException;

final class ApplicationKeys extends GroupKeySet {
    private int receivedGeneration;

    ApplicationKeys(Group group) throws IOException, IllegalAccessException {
        super(group.getSuite(), group.getTree().getSize(),
                new Secret(group.getKeySchedule().encryptionSecret.value().clone()));
    }

    // A failed open must leave the cached nonce intact for a later authenticated delivery.
    @Override
    public KeyGeneration get(ContentType type, LeafIndex sender, int generation, byte[] reuseGuard)
            throws IOException, IllegalAccessException {
        var cached = super.get(type, sender, generation, new byte[reuseGuard.length]);
        var nonce = cached.nonce.clone();
        for (int i = 0; i < reuseGuard.length; i++) {
            nonce[i] ^= reuseGuard[i];
        }
        receivedGeneration = generation;
        return new KeyGeneration(generation, new Secret(cached.key.clone()), new Secret(nonce));
    }

    @Override
    public KeyGeneration get(ContentType type, LeafIndex sender, byte[] reuseGuard)
            throws IOException, IllegalAccessException {
        var cached = super.get(type, sender, reuseGuard);
        var outgoing = new KeyGeneration(cached.generation, new Secret(cached.key.clone()), new Secret(cached.nonce.clone()));
        super.erase(type, sender, cached.generation);
        return outgoing;
    }

    @Override
    public void erase(ContentType type, LeafIndex sender, int generation) {
        // PrivateMessage.unprotect calls this after AEAD. The application still verifies the member signature.
    }

    void consumeReceived(LeafIndex sender) throws IOException, IllegalAccessException {
        super.erase(ContentType.APPLICATION, sender, receivedGeneration);
    }
}
