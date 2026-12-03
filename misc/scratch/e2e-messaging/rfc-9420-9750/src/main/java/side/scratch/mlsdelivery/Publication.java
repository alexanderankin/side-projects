package side.scratch.mlsdelivery;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.*;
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

    @Data
    @Accessors(chain = true)
    @Builder(toBuilder = true)
    @NoArgsConstructor
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    final class Application implements Publication {
        private String id;
        private String sender;
        private long epoch;
        private String wire;
    }

    @Data
    @Accessors(chain = true)
    @Builder(toBuilder = true)
    @NoArgsConstructor
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    final class Commit implements Publication {
        private String id;
        private String sender;
        private long epoch;
        private String wire;
        private String added;
        private String removed;
        private String welcome;
    }
}
