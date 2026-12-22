package asdf.plugin;

import asdf.model.AsdfConfig;
import info.ankin.projects.system.exec.Exec;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static asdf.plugin.SupportedEnvVar.*;

@Slf4j
public class ScriptRunner {
    private final Exec exec;
    private final Path plugin;
    @Getter
    private final Map<String, String> environment = new HashMap<>(System.getenv());

    public ScriptRunner(Exec exec, AsdfConfig config, Path plugin) {
        this.exec = exec;
        this.plugin = plugin;
        for (SupportedEnvVar variable : SupportedEnvVar.values())
            environment.remove(variable.name());
        environment.put("ASDF_DATA_DIR", config.getDataDir().toString());
        environment.put("ASDF_TOOL_VERSIONS_FILENAME", config.getToolVersionsFilename());
        environment.put(ASDF_PLUGIN_PATH.name(), plugin.toString());
        Integer concurrency = config.getAsdfSettings().getConcurrency();
        environment.put(ASDF_CONCURRENCY.name(), String.valueOf(
                concurrency == null ? Runtime.getRuntime().availableProcessors() : concurrency));
    }

    public ScriptRunner with(SupportedEnvVar variable, Object value) {
        environment.put(variable.name(), value.toString());
        return this;
    }

    public Path path(SupportedPluginScript script) {
        return plugin.resolve("bin").resolve(script.getBinaryName());
    }

    public boolean has(SupportedPluginScript script) {
        return Files.isRegularFile(path(script));
    }

    public void optional(SupportedPluginScript script) {
        if (has(script))
            run(script);
    }

    public void run(SupportedPluginScript script) {
        exec.run(command(script));
    }

    public String output(SupportedPluginScript script, String... args) {
        var stdout = new ByteArrayOutputStream();
        exec.run(command(script).setArguments(List.of(args)).streamStandardOutput(stdout));
        return stdout.toString(StandardCharsets.UTF_8).strip();
    }

    private Exec.ProcessConfig command(SupportedPluginScript script) {
        Path path = path(script);
        if (!has(script) || !Files.isExecutable(path))
            throw new IllegalStateException("Missing or non-executable plugin script " + path);
        log.trace("Running {}", path);
        return new Exec.ProcessConfig().setCommand(path.toString()).setEnvironment(environment);
    }
}
