package com.jki.common.p6spy;

import static org.assertj.core.api.Assertions.assertThat;

import org.hibernate.engine.jdbc.internal.FormatStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class P6SpySqlFormatterTest {

    private static final String CREATE = "create table note (id bigint not null, text varchar(255), primary key (id))";
    private static final String SELECT = "select n.id, n.text from note n where n.id = 1 and n.text = 'a'";

    private final P6SpySqlFormatter formatter = new P6SpySqlFormatter();

    private String format(String category, String sql) {
        return formatter.formatMessage(1, "", 5, category, "", sql, "");
    }

    @Test
    void queryUsesTheBasicFormatter() {
        assertThat(format("statement", SELECT))
                .isEqualTo("[statement] | 5 ms | " + FormatStyle.BASIC.getFormatter().format(SELECT))
                .contains("\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {"create", "CREATE", "Create", "alter", "ALTER", "comment", "COMMENT"})
    void ddlKeywordInAnyCaseUsesTheDdlFormatter(String keyword) {
        String sql = keyword + CREATE.substring("create".length());

        assertThat(format("statement", sql))
                .isEqualTo("[statement] | 5 ms | " + FormatStyle.DDL.getFormatter().format(sql));
    }

    @Test
    void ddlAndBasicFormattersDifferSoTheTestsAboveCanTellThemApart() {
        assertThat(FormatStyle.DDL.getFormatter().format(CREATE))
                .isNotEqualTo(FormatStyle.BASIC.getFormatter().format(CREATE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"  ", "\n\t "})
    void ddlWithLeadingWhitespaceStillUsesTheDdlFormatter(String padding) {
        String sql = padding + CREATE;

        assertThat(format("statement", sql))
                .isEqualTo("[statement] | 5 ms | " + FormatStyle.DDL.getFormatter().format(sql));
    }

    @ParameterizedTest
    @ValueSource(strings = {"commit", "rollback", "batch", "result", "", "STATEMENT"})
    void otherCategoriesKeepTheSqlAsIs(String category) {
        assertThat(format(category, SELECT)).isEqualTo("[" + category + "] | 5 ms | " + SELECT);
    }

    @Test
    void nullCategoryDoesNotThrow() {
        assertThat(format(null, SELECT)).isEqualTo("[null] | 5 ms | " + SELECT);
    }

    @Test
    void nullSqlDoesNotThrow() {
        assertThat(format("statement", null)).isEqualTo("[statement] | 5 ms | null");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\n"})
    void blankSqlIsKeptAsIs(String sql) {
        assertThat(format("statement", sql)).isEqualTo("[statement] | 5 ms | " + sql);
    }

    @Test
    void percentSignsInSqlAreNotTreatedAsFormatSpecifiers() {
        String sql = "select n.id from note n where n.text like '%s%d%n%'";

        assertThat(format("statement", sql)).contains("'%s%d%n%'");
        assertThat(format("commit", sql)).isEqualTo("[commit] | 5 ms | " + sql);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, Long.MAX_VALUE})
    void elapsedTimeIsPrintedInFull(long elapsed) {
        assertThat(formatter.formatMessage(1, "", elapsed, "commit", "", "", ""))
                .isEqualTo("[commit] | " + elapsed + " ms | ");
    }
}
