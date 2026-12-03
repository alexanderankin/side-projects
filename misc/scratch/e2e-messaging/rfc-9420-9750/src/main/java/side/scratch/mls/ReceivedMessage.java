package side.scratch.mls;

import lombok.Data;
import lombok.ToString;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@ToString(onlyExplicitlyIncluded = true)
public final class ReceivedMessage {
    @ToString.Include
    private String sender;
    private byte[] authenticatedData;
    private byte[] plaintext;

    public ReceivedMessage setAuthenticatedData(byte[] authenticatedData) {
        this.authenticatedData = authenticatedData == null ? null : authenticatedData.clone();
        return this;
    }

    public ReceivedMessage setPlaintext(byte[] plaintext) {
        this.plaintext = plaintext == null ? null : plaintext.clone();
        return this;
    }

    public byte[] getAuthenticatedData() {
        return authenticatedData == null ? null : authenticatedData.clone();
    }

    public byte[] getPlaintext() {
        return plaintext == null ? null : plaintext.clone();
    }
}
