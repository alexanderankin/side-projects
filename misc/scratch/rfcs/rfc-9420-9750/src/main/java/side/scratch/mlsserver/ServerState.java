package side.scratch.mlsserver;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;
import side.scratch.mlsdelivery.Delivery;
import side.scratch.mlsdelivery.Publication;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Data
@Accessors(chain = true)
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class ServerState {
    @Builder.Default
    private Map<String, Group> groups = Map.of();
    @Builder.Default
    private Map<String, KeyPackage> packages = Map.of();
    @Builder.Default
    private List<Mail> mailbox = List.of();
    @Builder.Default
    private Map<String, Accepted> accepted = Map.of();

    public ServerState setGroups(Map<String, Group> groups) {
        this.groups = Map.copyOf(groups);
        return this;
    }

    public ServerState setPackages(Map<String, KeyPackage> packages) {
        this.packages = Map.copyOf(packages);
        return this;
    }

    public ServerState setMailbox(List<Mail> mailbox) {
        this.mailbox = List.copyOf(mailbox);
        return this;
    }

    public ServerState setAccepted(Map<String, Accepted> accepted) {
        this.accepted = Map.copyOf(accepted);
        return this;
    }

    @Data
    @Accessors(chain = true)
    public static final class Group {
        private String creator;
        private long epoch;
        private Set<String> members = Set.of();

        public Group setMembers(Set<String> members) {
            this.members = Set.copyOf(members);
            return this;
        }
    }

    @Data
    @Accessors(chain = true)
    public static final class KeyPackage {
        private String wire;
        private Set<String> spent = Set.of();

        public KeyPackage setSpent(Set<String> spent) {
            this.spent = Set.copyOf(spent);
            return this;
        }
    }

    @Data
    @Accessors(chain = true)
    public static final class Mail {
        private String recipient;
        private Delivery delivery;
    }

    @Data
    @Accessors(chain = true)
    public static final class Accepted {
        private String groupId;
        private Publication publication;
    }
}
