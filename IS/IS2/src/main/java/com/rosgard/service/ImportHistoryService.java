package com.rosgard.service;

import com.rosgard.entity.AppUser;
import com.rosgard.entity.ImportOperation;
import com.rosgard.entity.ImportStatus;
import com.rosgard.repository.ImportOperationRepository;
import com.rosgard.security.CurrentUser;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class ImportHistoryService {

    @Inject
    ImportOperationRepository operations;
    @Inject
    Event<ImportOperation> changed;
    @PersistenceContext(unitName = "IS2")
    EntityManager em;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public long start(long userId, String fileName) {
        ImportOperation op = new ImportOperation();
        op.setUser(em.getReference(AppUser.class, userId));
        op.setStatus(ImportStatus.IN_PROGRESS);
        op.setFileName(fileName);
        op.setStartedAt(new Date());
        operations.save(op);
        changed.fire(op);
        return op.getId();
    }

    @Transactional(Transactional.TxType.MANDATORY)
    public ImportOperation markSuccess(long id, int added) {
        ImportOperation op = find(id);
        op.setStatus(ImportStatus.SUCCESS);
        op.setAddedCount(added);
        op.setFinishedAt(new Date());
        changed.fire(op);
        return op;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void finishFailed(long id, String message) {
        ImportOperation op = find(id);
        op.setStatus(ImportStatus.FAILED);
        op.setAddedCount(null);
        op.setFinishedAt(new Date());
        op.setMessage(message.length() > 4000 ? message.substring(0, 3997) + "..." : message);
        changed.fire(op);
    }

    @Transactional
    public Map<String, Object> view(long id) {
        return toView(find(id));
    }

    @Transactional
    public Map<String, Object> getPage(CurrentUser user, int offset, int size) {
        Long filter = user.isAdmin() ? null : user.getId();
        List<Map<String, Object>> items = operations.findPage(filter, offset, size).stream()
                .map(ImportHistoryService::toView).toList();
        return Map.of("items", items, "total", operations.count(filter));
    }

    public static Map<String, Object> toView(ImportOperation op) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", op.getId());
        m.put("status", op.getStatus().name());
        m.put("username", op.getUser().getUsername());
        m.put("addedCount", op.getStatus() == ImportStatus.SUCCESS ? op.getAddedCount() : null);
        m.put("fileName", op.getFileName());
        m.put("startedAt", op.getStartedAt());
        m.put("finishedAt", op.getFinishedAt());
        m.put("message", op.getMessage());
        return m;
    }

    private ImportOperation find(long id) {
        return operations.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Операция импорта " + id + " не найдена"));
    }
}
