package io.github.cansuukorkmmaz.shopsense.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SlugsTest {

    @ParameterizedTest
    @CsvSource({
            "Sci-Fi, sci-fi",
            "'  Action & Adventure ', action-adventure",
            "Belgesel Çekimleri, belgesel-cekimleri",
            "Işık ve Gölge, isik-ve-golge",
            "---, ''"
    })
    void createsUrlFriendlySlugs(String input, String expected) {
        assertThat(Slugs.of(input)).isEqualTo(expected);
    }
}
