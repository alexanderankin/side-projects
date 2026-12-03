package side.scratch.mls;

import lombok.Data;
import lombok.ToString;
import lombok.experimental.Accessors;

/**
 * Publish the Commit through an ordered delivery service before releasing its optional Welcome.
 */
@Data
@Accessors(chain = true)
@ToString(onlyExplicitlyIncluded = true)
public final class PreparedCommit {
    @ToString.Include
    private long baseEpoch;
    private byte[] commit;
    private byte[] welcome;

    public PreparedCommit setCommit(byte[] commit) {
        this.commit = commit == null ? null : commit.clone();
        return this;
    }

    public PreparedCommit setWelcome(byte[] welcome) {
        this.welcome = welcome == null ? null : welcome.clone();
        return this;
    }

    public byte[] getCommit() {
        return commit == null ? null : commit.clone();
    }

    public byte[] getWelcome() {
        return welcome == null ? null : welcome.clone();
    }
}
