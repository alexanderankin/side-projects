package side.scratch.mlsclient;

import lombok.Data;
import lombok.ToString;
import lombok.experimental.Accessors;
import side.scratch.mls.CipherSuite;

import java.util.List;
import java.util.Map;

@Data
@Accessors(chain = true)
@ToString(onlyExplicitlyIncluded = true)
public final class ClientState {
    private String device;
    private CipherSuite suite;
    private String privateKey;
    private Map<String, String> trustedKeys = Map.of();
    private long cursor;
    private List<Message> history = List.of();

    public ClientState setTrustedKeys(Map<String, String> trustedKeys) {
        this.trustedKeys = Map.copyOf(trustedKeys);
        return this;
    }

    public ClientState setHistory(List<Message> history) {
        this.history = List.copyOf(history);
        return this;
    }

    ClientState copy() {
        return new ClientState()
                .setDevice(device)
                .setSuite(suite)
                .setPrivateKey(privateKey)
                .setTrustedKeys(trustedKeys)
                .setCursor(cursor)
                .setHistory(history);
    }

    @Data
    @Accessors(chain = true)
    @ToString(onlyExplicitlyIncluded = true)
    public static final class Message {
        private String groupId;
        private String sender;
        private String text;

        Message copy() {
            return new Message().setGroupId(groupId).setSender(sender).setText(text);
        }
    }
}
