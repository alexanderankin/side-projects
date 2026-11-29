package side.scratch.mlsclient;

public interface ClientStore {
    /**
     * Returns null for a fresh client.
     */
    ClientState load();

    void save(ClientState state);
}
