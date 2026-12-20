package asdf;

import asdf.plugin.ScriptRunner;
import info.ankin.projects.system.exec.Exec;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static asdf.FilesSupport.filename;
import static asdf.plugin.SupportedEnvVar.ASDF_CMD_FILE;
import static asdf.plugin.SupportedPluginScript.EXEC_ENV;
import static asdf.plugin.SupportedPluginScript.EXEC_PATH;

@RequiredArgsConstructor
public class ToolCommands {
    private final Exec exec;
    private final Installations installations;
    private final Shims shims;

    public Command find(String command, Map<String, ToolVersions.Selection> current) {
        filename(command);
        var providers = shims.providers(command);
        for (var entry : current.entrySet()) {
            String name = entry.getKey();
            if (!providers.isEmpty() && providers.stream().noneMatch(p -> p.startsWith(name + " "))) {
                continue;
            }
            for (String version : entry.getValue().getVersions()) {
                if (version.equals("system")) {
                    for (Path bin : systemPath()) {
                        Path exe = bin.resolve(command);
                        if (executable(exe)) {
                            return new Command(exe, null, List.of());
                        }
                    }
                    continue;
                }
                Path install = installations.path(name, version);
                if (!Files.isDirectory(install)) {
                    continue;
                }
                var runner = installations.scripts(name, version);
                var bins = installations.binPaths(runner, install);
                for (Path bin : bins) {
                    Path exe = bin.resolve(command);
                    if (!executable(exe)) {
                        continue;
                    }
                    if (runner.has(EXEC_PATH)) {
                        String path = runner.output(EXEC_PATH, install.toString(), command, install.relativize(exe).toString());
                        exe = install.resolve(path).normalize();
                        if (!executable(exe)) {
                            throw new IllegalArgumentException("Invalid exec-path result " + exe);
                        }
                    }
                    return new Command(exe, runner, bins);
                }
            }
        }
        String hint = providers.isEmpty() ? "Check current versions or run asdf4j reshim"
                : "Available providers: " + String.join(", ", providers);
        throw new IllegalArgumentException("No active installation provides " + command + ". " + hint);
    }

    private boolean executable(Path path) {
        return Files.isRegularFile(path) && Files.isExecutable(path);
    }

    @SneakyThrows
    private List<Path> systemPath() {
        var result = new ArrayList<Path>();
        for (String entry : System.getenv().getOrDefault("PATH", "").split(File.pathSeparator)) {
            Path bin = Path.of(entry).toAbsolutePath().normalize();
            if (!entry.isEmpty() &&
                    Files.isDirectory(bin) &&
                    !(Files.exists(shims.directory()) &&
                            Files.isSameFile(bin, shims.directory()))) {
                result.add(bin);
            }
        }
        return result;
    }

    public void run(Command command, List<String> args) {
        var process = new Exec.ProcessConfig().setCommand(command.executable.toString()).setArguments(args);
        var runner = command.runner;
        if (runner != null) {
            var env = runner.getEnvironment();
            String bins = command.binPaths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
            env.put("PATH", bins + File.pathSeparator + env.getOrDefault("PATH", ""));
            process.setEnvironment(env);
            if (runner.has(EXEC_ENV)) {
                runner.with(ASDF_CMD_FILE, runner.path(EXEC_ENV));
                var bashArgs = new ArrayList<>(List.of("-c",
                        "source \"$ASDF_CMD_FILE\" && exec \"$@\"", "asdf4j", command.executable.toString()));
                bashArgs.addAll(args);
                process.setCommand("bash").setArguments(bashArgs);
            }
        }
        exec.run(process);
    }

    @Data
    public static class Command {
        private final Path executable;
        private final ScriptRunner runner;
        private final List<Path> binPaths;
    }
}
