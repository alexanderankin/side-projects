package side.scratch.mlsclient;

import lombok.Data;
import lombok.ToString;
import side.scratch.mls.CipherSuite;

import java.beans.ConstructorProperties;
import java.util.List;
import java.util.Map;

@Data
@ToString(onlyExplicitlyIncluded = true)
public final class ClientState {
    private final String device;
    private final CipherSuite suite;
    private final String privateKey;
    private final Map<String, String> trustedKeys;
    private final long cursor;
    private final List<Message> history;

    @ConstructorProperties({"device", "suite", "privateKey", "trustedKeys", "cursor", "history"})
    public ClientState(String device, CipherSuite suite, String privateKey, Map<String, String> trustedKeys,
                       long cursor, List<Message> history) {
        this.device = device;
        this.suite = suite;
        this.privateKey = privateKey;
        this.trustedKeys = Map.copyOf(trustedKeys);
        this.cursor = cursor;
        this.history = List.copyOf(history);
    }

    @Data
    @ToString(onlyExplicitlyIncluded = true)
    public static final class Message {
        private final String groupId;
        private final String sender;
        private final String text;
    }
}
