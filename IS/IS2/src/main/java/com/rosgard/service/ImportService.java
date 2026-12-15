package com.rosgard.service;

import com.rosgard.exception.ConflictException;
import com.rosgard.exception.InvalidRequestException;
import com.rosgard.imports.YamlVehicleParser;
import com.rosgard.security.CurrentUser;
import com.rosgard.transaction.TxRetry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolationException;

import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Сценарий импорта. Сам метод не транзакционный, он связывает три независимые транзакции:
 * <ol>
 *     <li>запись в историю «IN_PROGRESS»;</li>
 *     <li>импорт всех объектов файла (одна транзакция SERIALIZABLE, повторяется при конфликте
 *     сериализации);</li>
 *     <li>запись результата: SUCCESS с числом объектов или FAILED с причиной.</li>
 * </ol>
 */
@ApplicationScoped
public class ImportService {

    private static final Logger LOG = Logger.getLogger(ImportService.class.getName());

    @Inject
    ImportHistoryService history;
    @Inject
    VehicleImporter importer;
    @Inject
    TxRetry retry;

    private final YamlVehicleParser parser = new YamlVehicleParser();

    public Map<String, Object> run(CurrentUser user, String fileName, byte[] content) {
        user.requireAuthenticated();
        long opId = history.start(user.getId(), fileName);
        try {
            retry.call(() -> importer.importAll(opId, parser.parse(content)));
        } catch (RuntimeException e) {
            try {
                history.finishFailed(opId, describe(e));
            } catch (RuntimeException historyError) {
                LOG.log(Level.SEVERE, "Не удалось записать неуспешный импорт " + opId + " в историю", historyError);
            }
            throw e;
        }
        return history.view(opId);
    }

    private static String describe(RuntimeException e) {
        if (e instanceof InvalidRequestException ir) return String.join("\n", ir.getErrors());
        if (e instanceof ConflictException c) return String.join("\n", c.getErrors());
        if (e instanceof ConstraintViolationException cv) return cv.getMessage();
        LOG.log(Level.SEVERE, "Ошибка импорта", e);
        return "Внутренняя ошибка сервера при импорте";
    }
}
