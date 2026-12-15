package com.rosgard.rest;

import com.rosgard.entity.AppUser;
import com.rosgard.entity.Role;
import com.rosgard.exception.InvalidRequestException;
import com.rosgard.security.AuthFilter;
import com.rosgard.security.CurrentUser;
import com.rosgard.service.UserService;
import com.rosgard.transaction.TxRetry;
import jakarta.inject.Inject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthHandler {

    public record LoginRequest(String username, String role) {
    }

    @Inject
    UserService users;
    @Inject
    TxRetry retry;
    @Inject
    CurrentUser currentUser;
    @Context
    HttpServletRequest request;

    @POST
    @Path("/login")
    public Map<String, Object> login(LoginRequest body) {
        if (body == null) throw new InvalidRequestException("Пустой запрос");
        Role role = parseRole(body.role());
        // два одновременных первых входа под одним именем: второй упрётся в UNIQUE и повторит поиск
        AppUser user = retry.call(() -> users.login(body.username(), role), Set.of(TxRetry.UNIQUE_VIOLATION));

        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        HttpSession session = request.getSession(true);
        session.setAttribute(AuthFilter.USER_ID, user.getId());
        session.setAttribute(AuthFilter.USERNAME, user.getUsername());
        session.setAttribute(AuthFilter.ROLE, user.getRole().name());
        return Map.of("username", user.getUsername(), "role", user.getRole().name());
    }

    @GET
    @Path("/me")
    public Response me() {
        if (!currentUser.isAuthenticated())
            return Response.status(Response.Status.UNAUTHORIZED).type(MediaType.APPLICATION_JSON)
                    .entity(Map.of("errors", List.of("Требуется вход в систему"))).build();
        return Response.ok(Map.of("username", currentUser.getUsername(), "role", currentUser.getRole().name()))
                .build();
    }

    @POST
    @Path("/logout")
    public void logout() {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    private Role parseRole(String role) {
        if (role == null) throw new InvalidRequestException("Выберите роль");
        try {
            return Role.valueOf(role.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Неизвестная роль " + role + ", допустимы USER и ADMIN");
        }
    }
}
