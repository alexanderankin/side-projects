package asdf;

import lombok.Data;
import lombok.SneakyThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

import static asdf.FilesSupport.filename;
import static asdf.FilesSupport.pluginName;

public class ToolVersions {
    private final Path cwd;
    private final Path home;
    private final String file;
    private final Map<String, String> environment;

    public ToolVersions(Path cwd, Path home, String file, Map<String, String> environment) {
        this.cwd = cwd.toAbsolutePath().normalize();
        this.home = home.toAbsolutePath().normalize();
        this.file = filename(file);
        this.environment = environment;
    }

    private List<Path> candidates() {
        var paths = new LinkedHashSet<Path>();
        for (Path dir = cwd; dir != null; dir = dir.getParent()) {
            paths.add(dir.resolve(file));
            if (dir.equals(home)) {
                break;
            }
        }
        paths.add(home.resolve(file));
        return paths.stream().filter(Files::isRegularFile).toList();
    }

    /**
     * The closest entry wins independently for each tool.
     */
    @SneakyThrows
    public Map<String, Selection> current(List<String> knownPlugins) {
        var selections = new LinkedHashMap<String, Selection>();
        for (Path path : candidates()) {
            for (String line : Files.readAllLines(path)) {
                String entry = line.split("#", 2)[0].strip();
                if (entry.isEmpty()) {
                    continue;
                }
                var tokens = List.of(entry.split("\\s+"));
                if (tokens.size() == 1) {
                    throw new IllegalArgumentException("Missing version for " + entry + " in " + path);
                }
                selections.putIfAbsent(pluginName(tokens.getFirst()),
                        new Selection(tokens.subList(1, tokens.size()), path.toString()));
            }
        }
        var names = new LinkedHashSet<>(selections.keySet());
        names.addAll(knownPlugins);
        for (String name : names) {
            String key = "ASDF_" + name.toUpperCase(Locale.ROOT).replace('-', '_') + "_VERSION";
            String value = environment.get(key);
            if (value != null && !value.isBlank()) {
                selections.put(name, new Selection(List.of(value.strip().split("\\s+")), key));
            }
        }
        return selections;
    }

    @SneakyThrows
    public Path set(String name, List<String> versions, Target target) {
        pluginName(name);
        if (versions.isEmpty() || versions.stream().anyMatch(v -> !v.matches("[^\\s#]+"))) {
            throw new IllegalArgumentException("Expected one or more whitespace-free versions");
        }
        Path path = switch (target) {
            case LOCAL -> cwd.resolve(file);
            case HOME -> home.resolve(file);
            case PARENT -> candidates().stream().findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("No existing " + file + " found"));
        };
        if (Files.isSymbolicLink(path)) {
            path = path.toRealPath();
        }
        String text = Files.exists(path) ? Files.readString(path) : "";
        String newline = text.contains("\r\n") ? "\r\n" : "\n";
        String replacement = String.join(" ", versions);
        var pattern = Pattern.compile("(?m)^(\\h*" + Pattern.quote(name) + "\\h+)[^#\\r\\n]*?(\\h*(?:#.*)?)$");
        var matcher = pattern.matcher(text);
        if (matcher.find()) {
            text = text.substring(0, matcher.end(1)) + replacement + text.substring(matcher.start(2));
        } else {
            if (!text.isEmpty() && !text.endsWith("\n")) {
                text += newline;
            }
            text += name + " " + replacement + newline;
        }
        FilesSupport.write(path, text, false);
        return path;
    }

    public enum Target { LOCAL, PARENT, HOME }

    @Data
    public static class Selection {
        private final List<String> versions;
        private final String source;
    }
}
