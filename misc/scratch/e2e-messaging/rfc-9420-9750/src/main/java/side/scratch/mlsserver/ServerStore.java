package side.scratch.mlsserver;

public interface ServerStore {
    ServerState load();

    void save(ServerState state);
}
