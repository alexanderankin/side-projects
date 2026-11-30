package side.scratch.mlsdelivery;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public final class Delivery {
    public enum Kind { APPLICATION, COMMIT, WELCOME }

    private long sequence;
    private String groupId;
    private String sender;
    private Kind kind;
    private String wire;

    public Delivery copy() {
        return new Delivery().setSequence(sequence).setGroupId(groupId).setSender(sender).setKind(kind).setWire(wire);
    }
}
