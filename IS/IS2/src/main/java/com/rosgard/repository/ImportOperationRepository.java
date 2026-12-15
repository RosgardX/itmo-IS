package com.rosgard.repository;

import com.rosgard.entity.ImportOperation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class ImportOperationRepository {

    @PersistenceContext(unitName = "IS2")
    private EntityManager em;

    public ImportOperation save(ImportOperation op) {
        em.persist(op);
        em.flush();
        return op;
    }

    public Optional<ImportOperation> findById(long id) {
        return Optional.ofNullable(em.find(ImportOperation.class, id));
    }

    public List<ImportOperation> findPage(Long userId, int offset, int size) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<ImportOperation> q = cb.createQuery(ImportOperation.class);
        Root<ImportOperation> op = q.from(ImportOperation.class);
        q.where(byUser(cb, op, userId)).orderBy(cb.desc(op.get("id")));
        return em.createQuery(q).setFirstResult(offset).setMaxResults(size).getResultList();
    }

    public long count(Long userId) {
        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<Long> q = cb.createQuery(Long.class);
        Root<ImportOperation> op = q.from(ImportOperation.class);
        q.select(cb.count(op)).where(byUser(cb, op, userId));
        return em.createQuery(q).getSingleResult();
    }

    private Predicate byUser(CriteriaBuilder cb, Root<ImportOperation> op, Long userId) {
        return userId == null ? cb.conjunction() : cb.equal(op.get("user").get("id"), userId);
    }
}
