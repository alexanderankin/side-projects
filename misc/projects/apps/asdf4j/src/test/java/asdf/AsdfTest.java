package asdf;

import asdf.model.AsdfConfig;
import info.ankin.projects.system.exec.Exec;
import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AsdfTest {
    @TempDir
    Path dir;

    @Test
    @SneakyThrows
    void pluginToCommandAndBack() {
        var repo = dir.resolve("local plugin");
        script(repo, "list-all", "echo '1.0 1.2 1.3-rc1'");
        script(repo, "download", "echo \"$ASDF_INSTALL_VERSION\" > \"$ASDF_DOWNLOAD_PATH/version\"");
        script(repo, "list-bin-paths", "echo tools");
        script(repo, "exec-env", "export GREETING='hello world'");
        script(repo, "install", """
                mkdir -p "$ASDF_INSTALL_PATH/tools"
                cp "$ASDF_DOWNLOAD_PATH/version" "$ASDF_INSTALL_PATH/version"
                cat > "$ASDF_INSTALL_PATH/tools/greet" <<'SCRIPT'
                #!/bin/sh
                printf '%s\\n' "$GREETING" "$@" > "$ASDF_INSTALL_PATH/output"
                exit 7
                SCRIPT
                chmod +x "$ASDF_INSTALL_PATH/tools/greet"
                """);
        git(repo, "init", "-q");
        git(repo, "add", ".");
        git(repo, "-c", "user.email=test@example.org", "-c", "user.name=Test", "commit", "-qm", "plugin");

        var asdf = asdf();
        asdf.addPlugin("demo", repo.toString());
        assertEquals("demo", asdf.readPlugins().getFirst().getName());
        assertThrows(IllegalStateException.class, () -> asdf.addPlugin("demo", repo.toString()));
        asdf.set("demo", List.of("latest", "1.0"), ToolVersions.Target.LOCAL);
        assertEquals("demo 1.2 1.0\n", Files.readString(dir.resolve(".tool-versions")));
        asdf.install(null, null);
        Path install = dir.resolve("installs/demo/1.2");
        assertFalse(Files.exists(dir.resolve("downloads/demo/1.2")));
        assertEquals("1.2\n", Files.readString(install.resolve("version")));
        assertEquals(List.of("demo 1.0", "demo 1.2"), asdf.getShims().providers("greet"));
        assertEquals(install.resolve("tools/greet"), asdf.which("greet").getExecutable());
        var failure = assertThrows(Exec.ExecExitCodeException.class,
                () -> asdf.exec("greet", List.of("--version", "two words", "$HOME")));
        assertEquals(7, failure.getExitCode());
        assertEquals(List.of("hello world", "--version", "two words", "$HOME"), Files.readAllLines(install.resolve("output")));

        asdf.uninstall("demo", "1.2");
        assertEquals(dir.resolve("installs/demo/1.0/tools/greet"), asdf.which("greet").getExecutable());
        asdf.removePlugin("demo");
        assertFalse(Files.exists(dir.resolve("shims/greet")));
        assertFalse(Files.exists(dir.resolve("installs/demo")));
    }

    @Test
    @SneakyThrows
    void failedInstallCanBeRetriedAndExternalPathsAreNeverRemoved() {
        var asdf = asdf();
        var repo = dir.resolve("plugins/demo");
        script(repo, "install", "exit 5");
        assertThrows(Exec.ExecExitCodeException.class, () -> asdf.install("demo", "1"));
        assertFalse(Files.exists(dir.resolve("installs/demo/1")));
        script(repo, "install", "mkdir -p \"$ASDF_INSTALL_PATH/bin\"");
        asdf.install("demo", "1");
        assertTrue(Files.isDirectory(dir.resolve("installs/demo/1/bin")));
        assertThrows(IllegalArgumentException.class, () -> asdf.uninstall("demo", "path:" + dir));
        assertThrows(IllegalArgumentException.class, () -> asdf.uninstall("demo", ".."));
        assertThrows(IllegalArgumentException.class, () -> asdf.removePlugin("../demo"));
        assertTrue(Files.exists(repo));
    }

    @Test
    @SneakyThrows
    void cliInvokesPluginWithInheritedEnvironment() {
        script(dir.resolve("plugins/demo"), "list-all", "test -n \"$HOME\" && echo 1.0 2.0");
        var out = new StringWriter();
        var cli = AsdfCli.commandLine().setOut(new PrintWriter(out, true));
        assertEquals(0, cli.execute("--data-dir", dir.toString(), "--config", dir.resolve("config.json").toString(),
                "list", "all", "demo", "2"));
        assertEquals("2.0\n", out.toString());
    }

    private Asdf asdf() {
        return new Asdf(new AsdfConfig().setDataDir(dir).setConfigFile(dir.resolve("config.json"))
                .setToolVersionsFilename(".tool-versions"), dir, dir);
    }

    @SneakyThrows
    private void script(Path repo, String name, String body) {
        Path bin = Files.createDirectories(repo.resolve("bin"));
        Path script = Files.writeString(bin.resolve(name), "#!/bin/sh\nset -e\n" + body + "\n");
        assertTrue(script.toFile().setExecutable(true));
    }

    private void git(Path repo, String... args) {
        new Exec().run(new Exec.ProcessConfig().setWorkingDirectory(repo).setCommand("git").setArguments(List.of(args)));
    }
}
