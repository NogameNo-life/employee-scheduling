package org.acme.employeescheduling.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SessionHeaderTest {

    @Test
    void ordinaryIdsAreLoggedAsTheyAre() {
        assertThat(SessionHeader.forLog("f5b24e0e-633b-4a98-a395-a4af7365edfa"))
                .isEqualTo("f5b24e0e-633b-4a98-a395-a4af7365edfa");
        assertThat(SessionHeader.forLog("17331234567890.123")).isEqualTo("17331234567890.123");
        assertThat(SessionHeader.forLog(SessionHeader.DEFAULT_SESSION_ID)).isEqualTo("default_session_id");
        assertThat(SessionHeader.forLog(null)).isEqualTo("null");
    }

    @Test
    void lineBreaksCannotForgeLogLines() {
        String forged = SessionHeader.forLog("x\r\n2026-12-03 INFO Session admin: logged in");

        assertThat(forged).doesNotContain("\r", "\n", " ").startsWith("x__2026-12-03_INFO");
    }

    @Test
    void longIdsAreCut() {
        assertThat(SessionHeader.forLog("a".repeat(1000))).hasSize(SessionHeader.MAX_LOG_LENGTH + 1).endsWith("…");
    }
}
