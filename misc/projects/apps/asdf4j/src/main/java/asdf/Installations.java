package asdf;

import asdf.model.AsdfConfig;
import asdf.plugin.Plugins;
import asdf.plugin.ScriptRunner;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static asdf.FilesSupport.*;
import static asdf.plugin.SupportedEnvVar.*;
import static asdf.plugin.SupportedPluginScript.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

@RequiredArgsConstructor
public class Installations {
    private static final Pattern UNSTABLE = Pattern.compile(
            "(?i)(?:^|[._-]|(?<=\\d))(?:alpha|beta|rc|pre|preview|dev|snapshot|nightly|canary|milestone|a|b|m)(?:\\d|[._-]|$)");

    private final AsdfConfig config;
    private final Plugins plugins;

    public List<String> available(String name, String prefix) {
        return words(plugins.scripts(name).output(LIST_ALL)).stream()
                .filter(v -> prefix == null || v.startsWith(prefix))
                .toList();
    }

    public String latest(String name, String prefix) {
        var runner = plugins.scripts(name);
        if (runner.has(LATEST_STABLE)) {
            String latest = prefix == null ? runner.output(LATEST_STABLE) : runner.output(LATEST_STABLE, prefix);
            if (!latest.isBlank() && (prefix == null || latest.startsWith(prefix)))
                return filename(latest);
        }
        // Plugins order list-all from oldest to newest, including non-semver releases.
        return available(name, prefix).reversed().stream()
                .filter(v -> !UNSTABLE.matcher(v).find())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No stable version of " + name +
                        (prefix == null ? "" : " matching " + prefix)));
    }

    public String resolve(String name, String version) {
        if (version.equals("latest"))
            return latest(name, null);
        if (version.startsWith("latest:"))
            return latest(name, version.substring("latest:".length()));
        return version;
    }

    private Path root(String category, String name) {
        return directory(directory(config.getDataDir(), category), pluginName(name));
    }

    private String folder(String version) {
        if (version.startsWith("ref:")) {
            String ref = filename(version.substring(4));
            if (ref.matches(".*[\\s#:].*"))
                throw new IllegalArgumentException("Invalid Git ref " + ref);
            return "ref-" + ref;
        }
        if (version.equals("system") || version.startsWith("path:") || version.startsWith("ref-")
                || version.matches(".*[\\s#:].*") || version.startsWith("."))
            throw new IllegalArgumentException("Invalid managed version " + version);
        return filename(version);
    }

    public Path path(String name, String version) {
        if (version.startsWith("path:")) {
            Path path = Path.of(version.substring(5));
            if (!path.isAbsolute())
                throw new IllegalArgumentException("Expected an absolute path in " + version);
            return path.normalize();
        }
        return directory(root("installs", name), folder(version));
    }

    private Path download(String name, String version) {
        return directory(root("downloads", name), folder(version));
    }

    public List<String> installed(String name) {
        return children(root("installs", name)).stream()
                .filter(path -> Files.isDirectory(path, NOFOLLOW_LINKS))
                .map(path -> path.getFileName().toString())
                .filter(v -> !v.startsWith("."))
                .map(v -> v.startsWith("ref-") ? "ref:" + v.substring(4) : v)
                .toList();
    }

    public boolean present(String name, String version) {
        return version.equals("system") || Files.isDirectory(path(name, version));
    }

    ScriptRunner scripts(String name, String version) {
        boolean ref = version.startsWith("ref:");
        var runner = plugins.scripts(name)
                .with(ASDF_INSTALL_TYPE, ref ? "ref" : "version")
                .with(ASDF_INSTALL_VERSION, ref ? version.substring(4) : version)
                .with(ASDF_INSTALL_PATH, path(name, version));
        if (!version.startsWith("path:") && runner.has(DOWNLOAD))
            runner.with(ASDF_DOWNLOAD_PATH, download(name, version));
        return runner;
    }

    @SneakyThrows
    public boolean install(String name, String version) {
        if (version.equals("system"))
            return false;
        Path target = path(name, version);
        if (Files.isDirectory(target))
            return false;
        if (version.startsWith("path:"))
            throw new IllegalArgumentException("Missing external installation " + target);

        var runner = scripts(name, version);
        Files.createDirectories(target.getParent());
        Files.createDirectory(target);
        try {
            if (runner.has(DOWNLOAD)) {
                Files.createDirectories(download(name, version));
                runner.run(DOWNLOAD);
            }
            runner.run(INSTALL);
            if (!Files.isDirectory(target))
                throw new IllegalStateException("Plugin did not install into " + target);
        } catch (Exception e) {
            removeTree(target);
            throw e;
        } finally {
            if (runner.has(DOWNLOAD) && !config.getAsdfSettings().getAlwaysKeepDownload())
                removeTree(download(name, version));
        }
        return true;
    }

    public void uninstall(String name, String version) {
        // Resolve both managed paths before invoking a hook or deleting anything.
        Path download = download(name, version);
        Path target = path(name, version);
        if (!Files.isDirectory(target))
            throw new IllegalArgumentException("No installation at " + target);
        scripts(name, version).optional(UNINSTALL);
        removeTree(target);
        removeTree(download);
    }

    List<Path> binPaths(ScriptRunner runner, Path install) {
        var paths = runner.has(LIST_BIN_PATHS) ? words(runner.output(LIST_BIN_PATHS)) : List.of("bin");
        return paths.stream().map(relative -> {
            Path dir = install.resolve(relative).normalize();
            if (Path.of(relative).isAbsolute() || !dir.startsWith(install))
                throw new IllegalArgumentException("Invalid list-bin-paths entry " + relative);
            return dir;
        }).toList();
    }

    private static List<String> words(String output) {
        return output.isBlank() ? List.of() : Arrays.asList(output.split("\\s+"));
    }
}
