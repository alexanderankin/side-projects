package side.scratch.mlsdelivery;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Delivery {
    public enum Kind { APPLICATION, COMMIT, WELCOME }

    private long sequence;
    private String groupId;
    private String sender;
    private Kind kind;
    private String wire;
}
