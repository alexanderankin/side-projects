package side.scratch.mlsdelivery;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.Data;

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

    @Data
    final class Application implements Publication {
        private final String id;
        private final String sender;
        private final long epoch;
        private final String wire;
    }

    @Data
    final class Commit implements Publication {
        private final String id;
        private final String sender;
        private final long epoch;
        private final String wire;
        private final String added;
        private final String removed;
        private final String welcome;
    }
}
