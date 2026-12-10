package com.jki.common.p6spy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class P6SpySqlFormatterTest {

    private final P6SpySqlFormatter formatter = new P6SpySqlFormatter();

    @Test
    void breaksStatementIntoLines() {
        String message = formatter.formatMessage(1, "", 5, "statement", "", "select a from t where b = 1", "");

        assertThat(message).startsWith("[statement] | 5 ms | ").contains("\n");
    }

    @Test
    void leavesOtherCategoriesAsIs() {
        assertThat(formatter.formatMessage(1, "", 5, "commit", "", "", "")).isEqualTo("[commit] | 5 ms | ");
    }
}
