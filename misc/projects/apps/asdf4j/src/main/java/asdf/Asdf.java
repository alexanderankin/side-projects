package asdf;

import asdf.model.AsdfConfig;
import asdf.model.AsdfConfig.AsdfConfigReader;
import asdf.model.AsdfInfo;
import asdf.model.AsdfVersionProvider;
import asdf.plugin.Plugins;
import info.ankin.projects.system.exec.Exec;
import lombok.Getter;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@Getter
public class Asdf {
    final JsonMapper jsonMapper;
    final Exec exec;
    final AsdfConfigReader asdfConfigReader;
    final AsdfConfig asdfConfig;
    final AsdfConfig fromCli;
    final Plugins plugins;
    final ToolVersions toolVersions;
    final Installations installations;
    final Shims shims;
    final ToolCommands commands;

    public Asdf(AsdfConfig fromCli) {
        this(fromCli, Path.of(""), Path.of(System.getProperty("user.home")));
    }

    Asdf(AsdfConfig fromCli, Path cwd, Path home) {
        this.fromCli = fromCli;
        jsonMapper = JsonMapper.builder().findAndAddModules().build();
        exec = new Exec();
        asdfConfigReader = new AsdfConfigReader(jsonMapper);
        asdfConfig = asdfConfigReader.read(fromCli);
        plugins = new Plugins(asdfConfig, exec);
        toolVersions = new ToolVersions(cwd, home, asdfConfig.getToolVersionsFilename(), System.getenv());
        installations = new Installations(asdfConfig, plugins);
        shims = new Shims(asdfConfig, plugins, installations);
        commands = new ToolCommands(exec, installations, shims);
    }

    public AsdfInfo info() {
        return new AsdfInfo()
                .setVersion(new AsdfVersionProvider().getVersion()[0])
                .setEffectiveConfig(asdfConfig)
                .setConfigFromEnv(asdfConfigReader.fromEnv())
                .setConfigFromCli(fromCli)
                .setInstalledPlugins(readPlugins());
    }

    public List<AsdfInfo.InstalledPlugin> readPlugins() {
        return plugins.names().stream().map(plugins::info).toList();
    }

    public void addPlugin(String name, String url) {
        plugins.add(name, url);
    }

    public void updatePlugin(String name, String ref) {
        plugins.update(name, ref);
        shims.rebuild(name);
    }

    public void removePlugin(String name) {
        plugins.remove(name);
        shims.rebuild(name);
    }

    public Map<String, ToolVersions.Selection> current(String name) {
        var selections = toolVersions.current(plugins.names());
        if (name == null) {
            return selections;
        }
        var selected = selections.get(FilesSupport.pluginName(name));
        if (selected == null) {
            throw new IllegalArgumentException("No version set for " + name);
        }
        return Map.of(name, selected);
    }

    public Path set(String name, List<String> versions, ToolVersions.Target target) {
        var resolved = versions.stream().map(v -> installations.resolve(name, v)).toList();
        return toolVersions.set(name, resolved, target);
    }

    public void install(String name, String version) {
        if (version != null) {
            installVersions(name, List.of(version));
            return;
        }
        var selections = current(name);
        if (selections.isEmpty()) {
            throw new IllegalArgumentException("No versions configured in " + asdfConfig.getToolVersionsFilename());
        }
        selections.forEach((plugin, selection) -> installVersions(plugin, selection.getVersions()));
    }

    private void installVersions(String name, List<String> versions) {
        for (String version : versions) {
            String resolved = installations.resolve(name, version);
            if (installations.install(name, resolved)) {
                shims.rebuild(name);
            }
        }
    }

    public void uninstall(String name, String version) {
        installations.uninstall(name, version);
        shims.rebuild(name);
    }

    public ToolCommands.Command which(String command) {
        return commands.find(command, current(null));
    }

    public void exec(String command, List<String> args) {
        commands.run(which(command), args);
    }
}
