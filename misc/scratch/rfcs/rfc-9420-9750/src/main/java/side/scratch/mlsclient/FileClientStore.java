package side.scratch.mlsclient;

import side.scratch.mlsdelivery.JsonFile;

import java.nio.file.Path;

/**
 * Local demo storage. The identity and message history are plaintext in an owner-only file.
 */
public final class FileClientStore implements ClientStore {
    private final JsonFile<ClientState> file;

    public FileClientStore(Path path) {
        file = new JsonFile<>(path, ClientState.class);
    }

    @Override
    public ClientState load() {
        return file.load(null);
    }

    @Override
    public void save(ClientState state) {
        file.save(state);
    }
}
