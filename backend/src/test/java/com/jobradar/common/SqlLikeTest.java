package com.jobradar.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SqlLikeTest {

    @Test
    void escapesWildcardsAndEscapeChar() {
        assertEquals("100!%", SqlLike.escape(" 100% "));
        assertEquals("!%", SqlLike.escape("%"));
        assertEquals("a!_b", SqlLike.escape("a_b"));
        assertEquals("x!!y", SqlLike.escape("x!y"));
        assertEquals("Java 后端", SqlLike.escape("Java 后端"));
        assertEquals("", SqlLike.escape("   "));
        assertNull(SqlLike.escape(null));
    }
}
