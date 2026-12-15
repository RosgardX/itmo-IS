package com.rosgard.security;

import com.rosgard.entity.Role;
import com.rosgard.exception.AccessDeniedException;
import jakarta.enterprise.context.RequestScoped;
import lombok.Getter;

@RequestScoped
@Getter
public class CurrentUser {

    private long id;
    private String username;
    private Role role;

    public void set(long id, String username, Role role) {
        this.id = id;
        this.username = username;
        this.role = role;
    }

    public boolean isAuthenticated() {
        return username != null;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public void requireAuthenticated() {
        if (!isAuthenticated()) throw new AccessDeniedException("Требуется вход в систему");
    }
}
