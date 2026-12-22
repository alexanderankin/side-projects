package asdf.plugin;

import asdf.model.AsdfConfig;
import asdf.model.AsdfInfo.InstalledPlugin;
import info.ankin.projects.system.exec.Exec;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static asdf.FilesSupport.*;
import static asdf.plugin.SupportedEnvVar.*;
import static asdf.plugin.SupportedPluginScript.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

@RequiredArgsConstructor
public class Plugins {
    private final AsdfConfig config;
    private final Exec exec;

    private Path root() {
        return directory(config.getDataDir(), "plugins");
    }

    public List<String> names() {
        return children(root()).stream()
                .filter(path -> Files.isDirectory(path, NOFOLLOW_LINKS))
                .map(path -> path.getFileName().toString())
                .filter(name -> !name.startsWith("."))
                .toList();
    }

    public ScriptRunner scripts(String name) {
        Path path = directory(root(), pluginName(name));
        if (!Files.isDirectory(path))
            throw new IllegalArgumentException("Plugin " + name + " is missing. Run asdf4j plugin add " + name + " <git-url>");
        return new ScriptRunner(exec, config, path);
    }

    public InstalledPlugin info(String name) {
        Path path = directory(root(), pluginName(name));
        var plugin = new InstalledPlugin().setName(name);
        if (Files.exists(path.resolve(".git"))) {
            plugin.setUrl(readGit(path, "config", "--get", "remote.origin.url"));
            plugin.setVersion(readGit(path, "rev-parse", "--short", "HEAD"));
        }
        return plugin;
    }

    @SneakyThrows
    public void add(String name, String url) {
        Path path = directory(root(), pluginName(name));
        if (url == null || url.isBlank())
            throw new IllegalArgumentException("A Git URL is required for " + name);
        if (Files.exists(path, NOFOLLOW_LINKS))
            throw new IllegalStateException("Plugin " + name + " already exists");
        Files.createDirectories(root());
        Files.createDirectory(path);
        try {
            git(null, "clone", "--", url, path.toString());
            scripts(name).with(ASDF_PLUGIN_SOURCE_URL, url).optional(POST_PLUGIN_ADD);
        } catch (Exception e) {
            removeTree(path);
            throw e;
        }
    }

    public void update(String name, String ref) {
        var runner = scripts(name);
        Path path = root().resolve(name);
        if (!Files.exists(path.resolve(".git")))
            throw new IllegalArgumentException("No Git checkout for " + name);
        if (!readGit(path, "status", "--porcelain", "--untracked-files=no").isEmpty())
            throw new IllegalStateException("Plugin " + name + " has local changes");
        String before = readGit(path, "rev-parse", "HEAD");
        git(path, "fetch", "--tags", "origin");
        if (ref == null) {
            String branch = readGit(path, "symbolic-ref", "--short", "refs/remotes/origin/HEAD")
                    .substring("origin/".length());
            git(path, "switch", "--", branch);
            git(path, "merge", "--ff-only", "origin/" + branch);
        } else {
            String commit = readGit(path, "rev-parse", "--verify", "--end-of-options", ref + "^{commit}");
            git(path, "switch", "--detach", commit);
        }
        runner.with(ASDF_PLUGIN_PREV_REF, before)
                .with(ASDF_PLUGIN_POST_REF, readGit(path, "rev-parse", "HEAD"))
                .with(ASDF_PLUGIN_SOURCE_URL, readGit(path, "remote", "get-url", "origin"))
                .optional(POST_PLUGIN_UPDATE);
    }

    public void remove(String name) {
        var runner = scripts(name);
        Path installs = directory(directory(config.getDataDir(), "installs"), name);
        Path downloads = directory(directory(config.getDataDir(), "downloads"), name);
        runner.optional(PRE_PLUGIN_REMOVE);
        removeTree(installs);
        removeTree(downloads);
        removeTree(root().resolve(name));
    }

    private void git(Path path, String... args) {
        exec.run(gitCommand(path, args));
    }

    private String readGit(Path path, String... args) {
        var output = new ByteArrayOutputStream();
        var command = gitCommand(path, args).streamStandardOutput(output);
        if (args[0].equals("config"))
            command.setAllowedExitCodes(Set.of(0, 1));
        exec.run(command);
        return output.toString(StandardCharsets.UTF_8).strip();
    }

    private Exec.ProcessConfig gitCommand(Path path, String[] args) {
        return new Exec.ProcessConfig().setCommand("git").setWorkingDirectory(path).setArguments(List.of(args));
    }
}
