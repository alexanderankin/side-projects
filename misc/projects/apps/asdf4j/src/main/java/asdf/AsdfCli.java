package asdf;

import asdf.model.AsdfConfig;
import asdf.model.AsdfVersionProvider;
import info.ankin.projects.system.exec.Exec;
import picocli.AutoComplete;
import picocli.CommandLine;
import picocli.CommandLine.*;
import picocli.CommandLine.Model.CommandSpec;

import java.nio.file.Path;
import java.util.List;

@Command(name = "asdf4j",
        description = "Manage tool versions with asdf plugins",
        versionProvider = AsdfVersionProvider.class,
        mixinStandardHelpOptions = true,
        subcommands = {
                AsdfCli.PluginCli.class,
                AsdfCli.ListCli.class,
                AutoComplete.GenerateCompletion.class,
        })
public class AsdfCli {
    @Option(names = "--data-dir", description = "Plugin and installation directory (ASDF_DATA_DIR)")
    Path dataDir;
    @Option(names = "--config", description = "JSON settings file (ASDF4J_CONFIG_FILE)")
    Path config;
    @Option(names = "--tool-versions-filename", description = "Version file name (ASDF_TOOL_VERSIONS_FILENAME)")
    String filename;

    @Spec
    CommandSpec spec;
    private Asdf instance;

    public static void main(String[] args) {
        System.exit(commandLine().execute(args));
    }

    static CommandLine commandLine() {
        var cli = new CommandLine(new AsdfCli()).setExpandAtFiles(false);
        cli.getSubcommands().get("exec").setStopAtPositional(true);
        return cli.setExecutionExceptionHandler((error, command, result) -> {
            if (error instanceof Exec.ExecExitCodeException exit) {
                String executable = exit.getCompletedProcess().getConfig().getCommand();
                command.getErr().println(executable + " exited with code " + exit.getExitCode());
                return exit.getExitCode();
            }
            command.getErr().println("asdf4j: " + error.getMessage());
            return 1;
        });
    }

    private Asdf asdf() {
        if (instance == null) {
            instance = new Asdf(new AsdfConfig().setConfigFile(config).setDataDir(dataDir).setToolVersionsFilename(filename));
        }
        return instance;
    }

    private void print(String line) {
        spec.commandLine().getOut().println(line);
    }

    @Command(description = "Show effective config and installed plugins as JSON", mixinStandardHelpOptions = true)
    void info() {
        print(asdf().getJsonMapper().writerWithDefaultPrettyPrinter().writeValueAsString(asdf().info()));
    }

    @Command(description = "Show selected versions and their sources", mixinStandardHelpOptions = true)
    int current(@Parameters(arity = "0..1") String name) {
        boolean missing = false;
        for (var entry : asdf().current(name).entrySet()) {
            String plugin = entry.getKey();
            var selection = entry.getValue();
            for (String version : selection.getVersions()) {
                boolean present = asdf().getInstallations().present(plugin, version);
                missing |= !present;
                print(plugin + "\t" + version + "\t" + selection.getSource() + (present ? "" : "\t(missing)"));
            }
        }
        return missing ? 1 : 0;
    }

    @Command(description = "Write one or more versions to the version file", mixinStandardHelpOptions = true)
    void set(@Parameters(index = "0") String name,
             @Parameters(index = "1..", arity = "1..*") List<String> versions,
             @Option(names = {"-u", "--user", "--home"}, description = "Write to the home directory") boolean home,
             @Option(names = {"-p", "--parent"}, description = "Edit the nearest existing file") boolean parent) {
        if (home && parent) {
            throw new IllegalArgumentException("Choose either --home or --parent");
        }
        var target = home ? ToolVersions.Target.HOME : parent ? ToolVersions.Target.PARENT : ToolVersions.Target.LOCAL;
        print(asdf().set(name, versions, target).toString());
    }

    @Command(description = "Install an explicit version or the configured versions", mixinStandardHelpOptions = true)
    void install(@Parameters(index = "0", arity = "0..1") String name,
                 @Parameters(index = "1", arity = "0..1") String version) {
        asdf().install(name, version);
    }

    @Command(description = "Remove a managed version and its downloads", mixinStandardHelpOptions = true)
    void uninstall(@Parameters(index = "0") String name, @Parameters(index = "1") String version) {
        asdf().uninstall(name, version);
    }

    @Command(description = "Show the latest stable release, optionally matching a prefix", mixinStandardHelpOptions = true)
    void latest(@Parameters(index = "0", arity = "0..1") String name,
                @Parameters(index = "1", arity = "0..1") String prefix) {
        if (name != null) {
            print(asdf().getInstallations().latest(name, prefix));
            return;
        }
        for (String plugin : asdf().current(null).keySet()) {
            print(plugin + "\t" + asdf().getInstallations().latest(plugin, null));
        }
    }

    @Command(description = "Print a tool's installation directory", mixinStandardHelpOptions = true)
    void where(@Parameters(index = "0") String name, @Parameters(index = "1", arity = "0..1") String version) {
        var installs = asdf().getInstallations();
        String selected = version == null ? asdf().current(name).get(name).getVersions().getFirst() : version;
        if (selected.equals("system") || !installs.present(name, selected)) {
            throw new IllegalArgumentException("No installation for " + name + " " + selected);
        }
        print(installs.path(name, selected).toString());
    }

    @Command(description = "Print the active executable path", mixinStandardHelpOptions = true)
    void which(@Parameters String command) {
        print(asdf().which(command).getExecutable().toString());
    }

    @Command(description = "Rebuild command shims", mixinStandardHelpOptions = true)
    void reshim(@Parameters(arity = "0..1") String name) {
        asdf().getShims().rebuild(name);
    }

    @Command(description = "Show installed versions providing this command", mixinStandardHelpOptions = true)
    void shimversions(@Parameters String command) {
        asdf().getShims().providers(command).forEach(this::print);
    }

    @Command(description = "Run a command with the selected tool version")
    int exec(@Parameters(index = "0") String command,
             @Parameters(index = "1..", arity = "0..*") List<String> args) {
        var selected = asdf().which(command);
        try {
            asdf().getCommands().run(selected, args == null ? List.of() : args);
            return 0;
        } catch (Exec.ExecExitCodeException exit) {
            return exit.getExitCode();
        }
    }

    @Command(name = "list", description = "List installed versions", mixinStandardHelpOptions = true)
    static class ListCli implements Runnable {
        @ParentCommand
        AsdfCli root;
        @Parameters(arity = "0..1")
        String name;

        @Override
        public void run() {
            var asdf = root.asdf();
            for (String plugin : name == null ? asdf.getPlugins().names() : List.of(name)) {
                for (String version : asdf.getInstallations().installed(plugin)) {
                    root.print(plugin + "\t" + version);
                }
            }
        }

        @Command(description = "List available versions from a plugin", mixinStandardHelpOptions = true)
        void all(@Parameters(index = "0") String name, @Parameters(index = "1", arity = "0..1") String prefix) {
            root.asdf().getInstallations().available(name, prefix).forEach(root::print);
        }
    }

    @Command(name = "plugin", description = "Manage Git plugins", mixinStandardHelpOptions = true)
    static class PluginCli {
        @ParentCommand
        AsdfCli root;

        @Command(description = "Clone a plugin from a Git URL or local Git repository", mixinStandardHelpOptions = true)
        void add(@Parameters(index = "0") String name, @Parameters(index = "1") String gitUrl) {
            root.asdf().addPlugin(name, gitUrl);
        }

        @Command(description = "Remove a plugin, its downloads and all installed versions", mixinStandardHelpOptions = true)
        void remove(@Parameters String name) {
            root.asdf().removePlugin(name);
        }

        @Command(description = "List installed plugins", mixinStandardHelpOptions = true)
        void list(@Option(names = "--urls") boolean urls, @Option(names = "--refs") boolean refs) {
            for (String name : root.asdf().getPlugins().names()) {
                if (!urls && !refs) {
                    root.print(name);
                    continue;
                }
                var plugin = root.asdf().getPlugins().info(name);
                root.print(name + (urls ? "\t" + plugin.getUrl() : "") + (refs ? "\t" + plugin.getVersion() : ""));
            }
        }

        @Command(description = "Update one plugin or all plugins", mixinStandardHelpOptions = true)
        void update(@Parameters(index = "0", paramLabel = "<name|all>") String name,
                    @Parameters(index = "1", arity = "0..1") String ref) {
            var plugins = root.asdf().getPlugins();
            if (name.equals("all") && ref != null) {
                throw new IllegalArgumentException("A Git ref requires a single plugin");
            }
            for (String plugin : name.equals("all") ? plugins.names() : List.of(name)) {
                root.asdf().updatePlugin(plugin, ref);
            }
        }
    }
}
