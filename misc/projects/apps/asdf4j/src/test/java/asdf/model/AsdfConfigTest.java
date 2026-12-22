package asdf.model;

import lombok.SneakyThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AsdfConfigTest {
    private final AsdfConfig.AsdfConfigReader reader = new AsdfConfig.AsdfConfigReader(JsonMapper.builder().build());

    @Test
    void overridesOnlyReplaceProvidedValues() {
        var env = reader.fromEnv(Map.of("ASDF_DATA_DIR", "/env", "ASDF_TOOL_VERSIONS_FILENAME", ".versions"));
        var cli = new AsdfConfig().setDataDir(Path.of("/cli"));
        var config = reader.combineWith(cli, env, AsdfConfig.class);
        assertEquals(Path.of("/cli"), config.getDataDir());
        assertEquals(".versions", config.getToolVersionsFilename());
    }

    @Test
    @SneakyThrows
    void settingsInheritDefaults(@TempDir Path dir) {
        var file = Files.writeString(dir.resolve("settings.json"), "{\"concurrency\":3}");
        var config = reader.read(new AsdfConfig().setConfigFile(file));
        assertEquals(3, config.getAsdfSettings().getConcurrency());
        assertFalse(config.getAsdfSettings().getAlwaysKeepDownload());
    }
}
