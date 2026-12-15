package com.rosgard.service;

import com.rosgard.entity.AppUser;
import com.rosgard.entity.Role;
import com.rosgard.exception.InvalidRequestException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import jakarta.transaction.Transactional;

import java.util.regex.Pattern;

@ApplicationScoped
@Transactional
public class UserService {

    private static final Pattern USERNAME = Pattern.compile("[\\p{L}\\p{N}_.-]{1,50}");

    @PersistenceContext(unitName = "IS2")
    EntityManager em;

    public AppUser login(String username, Role role) {
        String name = username == null ? "" : username.trim();
        if (!USERNAME.matcher(name).matches())
            throw new InvalidRequestException("Имя пользователя: от 1 до 50 букв, цифр или символов _ . -");
        if (role == null) throw new InvalidRequestException("Выберите роль");

        CriteriaBuilder cb = em.getCriteriaBuilder();
        CriteriaQuery<AppUser> q = cb.createQuery(AppUser.class);
        Root<AppUser> u = q.from(AppUser.class);
        q.where(cb.equal(u.get("username"), name));
        AppUser user = em.createQuery(q).getResultStream().findFirst().orElseGet(() -> {
            AppUser created = new AppUser();
            created.setUsername(name);
            em.persist(created);
            return created;
        });
        user.setRole(role);
        em.flush();
        return user;
    }
}
