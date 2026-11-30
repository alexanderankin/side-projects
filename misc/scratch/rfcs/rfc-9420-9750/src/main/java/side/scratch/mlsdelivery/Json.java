package side.scratch.mlsdelivery;

import tools.jackson.databind.json.JsonMapper;

public final class Json {
    public static final JsonMapper MAPPER = JsonMapper.builder()
            // .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .findAndAddModules()
            .build();

    private Json() {
    }
}
