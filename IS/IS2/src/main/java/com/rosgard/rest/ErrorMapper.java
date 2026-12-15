package com.rosgard.rest;

import com.rosgard.exception.AccessDeniedException;
import com.rosgard.exception.ConflictException;
import com.rosgard.exception.InvalidRequestException;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

@Provider
public class ErrorMapper implements ExceptionMapper<Exception> {

    private static final Logger LOG = Logger.getLogger(ErrorMapper.class.getName());

    @Override
    public Response toResponse(Exception e) {
        // @Transactional оборачивает проверяемые исключения; разворачиваем до сути
        Throwable cause = unwrap(e);
        if (cause instanceof WebApplicationException w) return w.getResponse();
        if (cause instanceof ConstraintViolationException c) {
            return error(Response.Status.BAD_REQUEST, c.getConstraintViolations().stream()
                    .map(ConstraintViolation::getMessage).sorted().toList());
        }
        if (cause instanceof InvalidRequestException ir) return error(Response.Status.BAD_REQUEST, ir.getErrors());
        if (cause instanceof ConflictException c) return error(Response.Status.CONFLICT, c.getErrors());
        if (cause instanceof OptimisticLockException)
            return error(Response.Status.CONFLICT, List.of("Объект изменил или удалил другой пользователь. Обновите данные и повторите"));
        if (cause instanceof AccessDeniedException) return error(Response.Status.FORBIDDEN, List.of(cause.getMessage()));
        if (cause instanceof ProcessingException)
            return error(Response.Status.BAD_REQUEST, List.of("Некорректный JSON в запросе"));
        if (cause instanceof EntityNotFoundException) return error(Response.Status.NOT_FOUND, List.of(cause.getMessage()));
        LOG.log(Level.SEVERE, "Необработанная ошибка", e);
        return error(Response.Status.INTERNAL_SERVER_ERROR, List.of("Внутренняя ошибка сервера"));
    }

    private static Throwable unwrap(Throwable e) {
        Throwable t = e;
        while (t instanceof jakarta.transaction.TransactionalException && t.getCause() != null) t = t.getCause();
        return t;
    }

    private Response error(Response.Status status, List<String> errors) {
        return Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("errors", errors))
                .build();
    }
}
