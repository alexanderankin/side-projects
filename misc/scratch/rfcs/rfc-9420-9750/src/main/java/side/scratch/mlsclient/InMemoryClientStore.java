package side.scratch.mlsclient;

public final class InMemoryClientStore implements ClientStore {
    private volatile ClientState state;

    @Override
    public ClientState load() {
        return state;
    }

    @Override
    public void save(ClientState state) {
        this.state = state;
    }
}
