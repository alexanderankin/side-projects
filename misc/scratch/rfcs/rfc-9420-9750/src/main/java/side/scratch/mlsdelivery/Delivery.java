package side.scratch.mlsdelivery;

import lombok.*;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Delivery {
    private long sequence;
    private String groupId;
    private String sender;
    private Kind kind;
    private String wire;

    public enum Kind { APPLICATION, COMMIT, WELCOME }
}
