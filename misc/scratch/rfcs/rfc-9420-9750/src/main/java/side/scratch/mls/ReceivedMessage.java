package side.scratch.mls;

import lombok.Data;
import lombok.ToString;

@Data
@ToString(onlyExplicitlyIncluded = true)
public final class ReceivedMessage {
    @ToString.Include
    private final String sender;
    private final byte[] authenticatedData;
    private final byte[] plaintext;

    ReceivedMessage(String sender, byte[] authenticatedData, byte[] plaintext) {
        this.sender = sender;
        this.authenticatedData = authenticatedData.clone();
        this.plaintext = plaintext.clone();
    }

    public byte[] getAuthenticatedData() {
        return authenticatedData.clone();
    }

    public byte[] getPlaintext() {
        return plaintext.clone();
    }
}
