package com.jobradar.common;

/** LIKE 模糊检索参数转义：将通配符按字面量匹配（配合 SQL 中的 escape '!'）。 */
public final class SqlLike {
    private SqlLike() {
    }

    public static String escape(String raw) {
        if (raw == null) return null;
        String t = raw.trim();
        if (t.isEmpty()) return t;
        return t.replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }
}
