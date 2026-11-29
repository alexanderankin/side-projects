package side.scratch.mlsdelivery;

import lombok.Data;

@Data
public final class Delivery {
    public enum Kind { APPLICATION, COMMIT, WELCOME }

    private final long sequence;
    private final String groupId;
    private final String sender;
    private final Kind kind;
    private final String wire;
}
