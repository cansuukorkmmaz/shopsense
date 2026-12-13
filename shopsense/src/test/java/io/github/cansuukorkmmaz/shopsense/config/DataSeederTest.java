package io.github.cansuukorkmmaz.shopsense.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DataSeederTest {

    @Test
    void parsesQuotedCsvFields() {
        String[] row = DataSeeder.parseCsvLine(
                "i00001,The Last Machine,Sci-Fi,\"A story featuring space, \"\"androids\"\" and time\",86.90,63");

        assertThat(row).containsExactly("i00001", "The Last Machine", "Sci-Fi",
                "A story featuring space, \"androids\" and time", "86.90", "63");
    }

    @Test
    void keepsEmptyFields() {
        assertThat(DataSeeder.parseCsvLine("a,,c,")).containsExactly("a", "", "c", "");
    }
}
