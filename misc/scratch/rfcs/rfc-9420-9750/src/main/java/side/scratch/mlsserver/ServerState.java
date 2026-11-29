package side.scratch.mlsserver;

import lombok.Data;
import side.scratch.mlsdelivery.Delivery;
import side.scratch.mlsdelivery.Publication;

import java.beans.ConstructorProperties;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Data
public final class ServerState {
    private final Map<String, Group> groups;
    private final Map<String, KeyPackage> packages;
    private final List<Mail> mailbox;
    private final Map<String, Accepted> accepted;

    @ConstructorProperties({"groups", "packages", "mailbox", "accepted"})
    public ServerState(Map<String, Group> groups, Map<String, KeyPackage> packages, List<Mail> mailbox,
                       Map<String, Accepted> accepted) {
        this.groups = Map.copyOf(groups);
        this.packages = Map.copyOf(packages);
        this.mailbox = List.copyOf(mailbox);
        this.accepted = Map.copyOf(accepted);
    }

    public static ServerState empty() {
        return new ServerState(Map.of(), Map.of(), List.of(), Map.of());
    }

    @Data
    public static final class Group {
        private final String creator;
        private final long epoch;
        private final Set<String> members;

        @ConstructorProperties({"creator", "epoch", "members"})
        public Group(String creator, long epoch, Set<String> members) {
            this.creator = creator;
            this.epoch = epoch;
            this.members = Set.copyOf(members);
        }
    }

    @Data
    public static final class KeyPackage {
        private final String wire;
        private final Set<String> spent;

        @ConstructorProperties({"wire", "spent"})
        public KeyPackage(String wire, Set<String> spent) {
            this.wire = wire;
            this.spent = Set.copyOf(spent);
        }
    }

    @Data
    public static final class Mail {
        private final String recipient;
        private final Delivery delivery;
    }

    @Data
    public static final class Accepted {
        private final String groupId;
        private final Publication publication;
    }
}
