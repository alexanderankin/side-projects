package asdf.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.json.JsonMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.experimental.Accessors;

import java.net.URI;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

@Data
@Accessors(chain = true)
@JsonIgnoreProperties(ignoreUnknown = true)
public class AsdfConfig {
    private static final AsdfConfig DEFAULTS = new AsdfConfig()
            .setToolVersionsFilename(".tool-versions")
            .setDataDir(Path.of(System.getProperty("user.home"), ".asdf"))
            .setConfigFile(Path.of(System.getProperty("user.home"), ".config", "asdf4j.json"));

    @JsonAlias("ASDF_TOOL_VERSIONS_FILENAME")
    String toolVersionsFilename;

    @JsonAlias("ASDF_DATA_DIR")
    @JsonSerialize(using = SerDe.PathSerializer.class)
    @JsonDeserialize(using = SerDe.PathDeserializer.class)
    Path dataDir;

    /**
     * contains file with {@link AsdfSettings} object
     */
    @JsonSerialize(using = SerDe.PathSerializer.class)
    @JsonDeserialize(using = SerDe.PathDeserializer.class)
    @JsonAlias("ASDF4J_CONFIG_FILE")
    Path configFile;

    /**
     * asdf hardcodes this as of this writing
     */
    URI pluginIndexUrl = URI.create("https://github.com/asdf-vm/asdf-plugins.git");

    AsdfSettings asdfSettings;

    /**
     * things stored in the config file
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    @Data
    @Accessors(chain = true)
    public static class AsdfSettings {
        private static final AsdfSettings DEFAULTS = new AsdfSettings()
                .setAlwaysKeepDownload(false);

        /**
         * default false
         */
        Boolean alwaysKeepDownload;

        // plugin short name repository not designed yet
        // /**
        //  * default true
        //  */
        // Boolean disablePluginShortNameRepository;

        /**
         * null uses all CPUs
         */
        Integer concurrency;
    }

    @RequiredArgsConstructor
    public static class AsdfConfigReader {
        private static final TypeReference<Map<String, Object>> MAP_TYPE_REFERENCE = new TypeReference<>() {
        };
        private final JsonMapper jsonMapper;

        public AsdfConfig read() {
            return read(null);
        }

        @SneakyThrows
        public AsdfConfig read(AsdfConfig cliArgumentValues) {
            var config = combineWith(fromEnv(), DEFAULTS, AsdfConfig.class);
            if (cliArgumentValues != null)
                config = combineWith(cliArgumentValues, config, AsdfConfig.class);

            config.dataDir = config.dataDir.toAbsolutePath().normalize();
            config.configFile = config.configFile.toAbsolutePath().normalize();
            var file = config.configFile.toFile();
            var settings = file.exists() ? jsonMapper.readValue(file, AsdfSettings.class) : new AsdfSettings();
            config.asdfSettings = combineWith(settings, AsdfSettings.DEFAULTS, AsdfSettings.class);
            var concurrency = config.asdfSettings.concurrency;
            if (concurrency != null && concurrency < 1)
                throw new IllegalArgumentException("concurrency must be positive");
            return config;
        }

        public AsdfConfig fromEnv() {
            return fromEnv(System.getenv());
        }

        public AsdfConfig fromEnv(Map<String, String> env) {
            var values = new LinkedHashMap<String, String>();
            for (String key : new String[]{"ASDF_TOOL_VERSIONS_FILENAME", "ASDF_DATA_DIR", "ASDF4J_CONFIG_FILE"}) {
                if (env.containsKey(key) && !env.get(key).isBlank())
                    values.put(key, env.get(key));
            }
            return jsonMapper.convertValue(values, AsdfConfig.class);
        }

        public <T> T combineWith(T overrides, T defaults, Class<T> type) {
            var merged = jsonMapper.convertValue(defaults, MAP_TYPE_REFERENCE);
            jsonMapper.convertValue(overrides, MAP_TYPE_REFERENCE).forEach((key, value) -> {
                if (value != null)
                    merged.put(key, value);
            });
            return jsonMapper.convertValue(merged, type);
        }
    }
}
