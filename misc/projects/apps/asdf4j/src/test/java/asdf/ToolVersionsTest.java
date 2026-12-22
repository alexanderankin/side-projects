package asdf;

import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ToolVersionsTest {
    @TempDir
    Path home;

    @Test
    @SneakyThrows
    void inheritsPerToolAndHonorsEnvironment() {
        Path cwd = Files.createDirectories(home.resolve("project/src"));
        Files.writeString(home.resolve(".versions"), "one 1\ntwo 2\n");
        Files.writeString(cwd.getParent().resolve(".versions"), "one 3 4 # fallback\nmy-tool 1\n");
        var files = new ToolVersions(cwd, home, ".versions", Map.of("ASDF_MY_TOOL_VERSION", "ref:main system"));
        var current = files.current(List.of());
        assertEquals(List.of("3", "4"), current.get("one").getVersions());
        assertEquals(List.of("2"), current.get("two").getVersions());
        assertEquals(List.of("ref:main", "system"), current.get("my-tool").getVersions());
        assertEquals("ASDF_MY_TOOL_VERSION", current.get("my-tool").getSource());
    }

    @Test
    @SneakyThrows
    void editsOnlyTheSelectedEntry() {
        Path cwd = Files.createDirectory(home.resolve("project"));
        var file = Files.writeString(home.resolve(".versions"), "# tools\r\n  one\t1 2  # pin\r\nother 3");
        var files = new ToolVersions(cwd, home, ".versions", Map.of());
        files.set("one", List.of("4", "system"), ToolVersions.Target.PARENT);
        assertEquals("# tools\r\n  one\t4 system  # pin\r\nother 3", Files.readString(file));
        assertFalse(Files.exists(cwd.resolve(".versions")));
    }
}
