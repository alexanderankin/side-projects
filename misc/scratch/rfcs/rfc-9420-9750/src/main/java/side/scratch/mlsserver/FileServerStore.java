package side.scratch.mlsserver;

import side.scratch.mlsdelivery.JsonFile;

import java.nio.file.Path;

public final class FileServerStore implements ServerStore {
    private final JsonFile<ServerState> file;

    public FileServerStore(Path path) {
        file = new JsonFile<>(path, ServerState.class);
    }

    @Override
    public ServerState load() {
        return file.load(ServerState.empty());
    }

    @Override
    public void save(ServerState state) {
        file.save(state);
    }
}
