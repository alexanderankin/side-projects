package side.scratch.mlsdelivery;

import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;

/**
 * Whole-file snapshots for a single process. Replaces the previous snapshot after a complete write.
 */
public final class JsonFile<T> {
    private final Path path;
    private final Class<T> type;

    public JsonFile(Path path, Class<T> type) {
        this.path = path.toAbsolutePath();
        this.type = type;
    }

    public T load(T initial) {
        try (var input = Files.newInputStream(path)) {
            T result = Json.MAPPER.readValue(input, type);
            if (result == null) {
                throw new IOException("Snapshot is empty");
            }
            return result;
        } catch (NoSuchFileException e) {
            return initial;
        } catch (JacksonException e) {
            throw new IllegalStateException("Could not parse " + path, e);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + path, e);
        }
    }

    public void save(T state) {
        try {
            Path parent = path.getParent();
            Files.createDirectories(parent);
            var permissions = PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));
            Path temp = Files.createTempFile(parent, ".mls-", ".tmp", permissions);
            try {
                byte[] bytes = Json.MAPPER.writeValueAsBytes(state);
                try (var channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                    Channels.newOutputStream(channel).write(bytes);
                    channel.force(true);
                }
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (JacksonException e) {
            throw new IllegalStateException("Could not encode " + path, e);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not write " + path, e);
        }
    }
}
