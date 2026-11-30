package side.scratch.mlsdelivery;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.Data;
import lombok.experimental.Accessors;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Publication.Application.class, name = "application"),
        @JsonSubTypes.Type(value = Publication.Commit.class, name = "commit")
})
public sealed interface Publication permits Publication.Application, Publication.Commit {
    String getId();

    String getSender();

    long getEpoch();

    String getWire();

    Publication copy();

    @Data
    @Accessors(chain = true)
    final class Application implements Publication {
        private String id;
        private String sender;
        private long epoch;
        private String wire;

        @Override
        public Application copy() {
            return new Application().setId(id).setSender(sender).setEpoch(epoch).setWire(wire);
        }
    }

    @Data
    @Accessors(chain = true)
    final class Commit implements Publication {
        private String id;
        private String sender;
        private long epoch;
        private String wire;
        private String added;
        private String removed;
        private String welcome;

        @Override
        public Commit copy() {
            return new Commit().setId(id).setSender(sender).setEpoch(epoch).setWire(wire)
                    .setAdded(added).setRemoved(removed).setWelcome(welcome);
        }
    }
}
