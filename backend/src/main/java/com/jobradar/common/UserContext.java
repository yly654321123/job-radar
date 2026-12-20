package com.jobradar.common;

public class UserContext {
    public record CurrentUser(Long id, String role, String username) {}

    private static final ThreadLocal<CurrentUser> HOLDER = new ThreadLocal<>();

    public static void set(CurrentUser user) {
        HOLDER.set(user);
    }

    public static Long userId() {
        CurrentUser u = HOLDER.get();
        return u == null ? null : u.id();
    }

    public static String role() {
        CurrentUser u = HOLDER.get();
        return u == null ? null : u.role();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
