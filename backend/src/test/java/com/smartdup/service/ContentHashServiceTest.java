package com.smartdup.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ContentHashServiceTest {

    private final ContentHashService service = new ContentHashService();

    @Test
    void producesKnownSha256Hex() {
        assertThat(service.sha256("hello"))
                .isEqualTo("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");
    }

    @Test
    void isDeterministicAndLowercaseHex() {
        String first = service.sha256("lucie marie\nparis");
        String second = service.sha256("lucie marie\nparis");

        assertThat(first).isEqualTo(second).hasSize(64).matches("^[0-9a-f]{64}$");
    }

    @Test
    void detectsDifferentContent() {
        assertThat(service.sha256("paris"))
                .isNotEqualTo(service.sha256("lyon"));
    }

    @Test
    void rejectsNullContent() {
        assertThatThrownBy(() -> service.sha256(null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
