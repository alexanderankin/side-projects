package side.scratch.mls;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CredentialsTest {
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "alice phone", "álîce", "-alice", "alice/bob",
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void rejectsAmbiguousOrOversizedDeviceIds(String id) {
        assertThrows(IllegalArgumentException.class, () -> Credentials.validateId(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"A", "alice.phone-2", "bob_ipad", "7",
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void acceptsBoundedAsciiDeviceIds(String id) {
        assertEquals(id, Credentials.validateId(id));
    }
}
