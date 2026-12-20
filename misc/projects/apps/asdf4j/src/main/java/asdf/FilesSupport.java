package asdf;

import lombok.SneakyThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.Comparator;
import java.util.List;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

public final class FilesSupport {
    private FilesSupport() {}

    public static String pluginName(String name) {
        if (!name.matches("[a-z0-9_][a-z0-9_-]{0,199}"))
            throw new IllegalArgumentException("Invalid plugin name " + name);
        return name;
    }

    public static String filename(String name) {
        if (name.isBlank() || name.equals(".") || name.equals("..") || name.contains("/")
                || name.contains("\\") || name.contains("\n") || name.contains("\r"))
            throw new IllegalArgumentException("Expected a single filename, got " + name);
        return name;
    }

    public static Path directory(Path parent, String name) {
        Path path = parent.resolve(filename(name));
        if (Files.isSymbolicLink(path))
            throw new IllegalArgumentException("Refusing to manage a linked directory " + path);
        return path;
    }

    @SneakyThrows
    public static List<Path> children(Path directory) {
        if (!Files.isDirectory(directory))
            return List.of();
        try (var paths = Files.list(directory)) {
            return paths.sorted().toList();
        }
    }

    @SneakyThrows
    public static void removeTree(Path path) {
        if (!Files.exists(path, NOFOLLOW_LINKS))
            return;
        try (var paths = Files.walk(path)) {
            for (Path child : paths.sorted(Comparator.reverseOrder()).toList())
                Files.delete(child);
        }
    }

    @SneakyThrows
    public static void write(Path path, String content, boolean executable) {
        Files.createDirectories(path.getParent());
        Path temp = Files.createTempFile(path.getParent(), ".asdf4j-", ".tmp");
        try {
            Files.writeString(temp, content);
            if (Files.isRegularFile(path, NOFOLLOW_LINKS)
                    && Files.getFileAttributeView(path, PosixFileAttributeView.class) != null)
                Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(path));
            if (executable && !temp.toFile().setExecutable(true))
                throw new IllegalStateException("Cannot make executable " + path);
            Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
