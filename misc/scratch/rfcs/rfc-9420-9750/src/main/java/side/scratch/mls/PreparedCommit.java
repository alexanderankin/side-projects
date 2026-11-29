package side.scratch.mls;

import lombok.Data;
import lombok.ToString;

/**
 * Publish the Commit through an ordered delivery service before releasing its optional Welcome.
 */
@Data
@ToString(onlyExplicitlyIncluded = true)
public final class PreparedCommit {
    @ToString.Include
    private final long baseEpoch;
    private final byte[] commit;
    private final byte[] welcome;

    PreparedCommit(long baseEpoch, byte[] commit, byte[] welcome) {
        this.baseEpoch = baseEpoch;
        this.commit = commit.clone();
        this.welcome = welcome == null ? null : welcome.clone();
    }

    public byte[] getCommit() {
        return commit.clone();
    }

    public byte[] getWelcome() {
        return welcome == null ? null : welcome.clone();
    }
}
