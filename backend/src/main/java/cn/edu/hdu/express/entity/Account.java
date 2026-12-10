package cn.edu.hdu.express.entity;

import java.time.LocalDateTime;

public record Account(String id, String number, String name, String phone, String passwordHash,
                      Role role, boolean mustChangePassword, int failedLoginCount, LocalDateTime blockedUntil) {
    @Override
    public String toString() {
        return "Account[id=" + id + "]";
    }
}
