package side.scratch.mlsclient;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;
import side.scratch.mls.CipherSuite;

import java.util.List;
import java.util.Map;

@Data
@Accessors(chain = true)
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@ToString(onlyExplicitlyIncluded = true)
public final class ClientState {
    private String device;
    private CipherSuite suite;
    private String privateKey;
    @Builder.Default
    private Map<String, String> trustedKeys = Map.of();
    private long cursor;
    @Builder.Default
    private List<Message> history = List.of();

    public ClientState setTrustedKeys(Map<String, String> trustedKeys) {
        this.trustedKeys = Map.copyOf(trustedKeys);
        return this;
    }

    public ClientState setHistory(List<Message> history) {
        this.history = List.copyOf(history);
        return this;
    }

    @Data
    @Accessors(chain = true)
    @Builder(toBuilder = true)
    @NoArgsConstructor
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    @ToString(onlyExplicitlyIncluded = true)
    public static final class Message {
        private String groupId;
        private String sender;
        private String text;
    }
}
