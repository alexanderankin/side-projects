package side.scratch.mlsserver;

public final class InMemoryServerStore implements ServerStore {
    private volatile ServerState state = new ServerState();

    @Override
    public ServerState load() {
        return state;
    }

    @Override
    public void save(ServerState state) {
        this.state = state;
    }
}
