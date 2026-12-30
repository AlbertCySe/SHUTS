package com.highway.tolling.security;

import com.highway.tolling.model.User;
import com.highway.tolling.model.UserRole;

import java.io.Serializable;

/** Who is logged in. Kept in the session; passwordHash is only used to notice a changed password. */
public record AuthenticatedUser(Long userId, UserRole role, String passwordHash) implements Serializable {

    static AuthenticatedUser of(User user) {
        return new AuthenticatedUser(user.getUserId(), user.getRole(), user.getPasswordHash());
    }

    @Override
    public String toString() {
        return "User " + userId + " (" + role + ")";
    }
}
