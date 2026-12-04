package com.omnimemory.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ApiKeyHasherTest {

    private final ApiKeyHasher hasher = new ApiKeyHasher();

    @Test
    void generatesPrefixedUniqueRawKeys() {
        String key1 = hasher.generateRawKey();
        String key2 = hasher.generateRawKey();

        assertThat(key1).startsWith("omni_").hasSizeGreaterThan(20);
        assertThat(key1).isNotEqualTo(key2);
    }

    @Test
    void hashesDeterministicallyToHexSha256() {
        String hash1 = hasher.hash("omni_test_key");
        String hash2 = hasher.hash("omni_test_key");

        assertThat(hash1).hasSize(64).isEqualTo(hash2);
        assertThat(hash1).isNotEqualTo(hasher.hash("omni_other_key"));
    }

    @Test
    void rejectsBlankApiKey() {
        assertThatThrownBy(() -> hasher.hash(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
