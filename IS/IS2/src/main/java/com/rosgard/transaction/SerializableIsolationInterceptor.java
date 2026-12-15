package com.rosgard.transaction;

import jakarta.annotation.Priority;
import jakarta.annotation.Resource;
import jakarta.interceptor.AroundInvoke;
import jakarta.interceptor.Interceptor;
import jakarta.interceptor.InvocationContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.TransactionSynchronizationRegistry;

@SerializableIsolation
@Interceptor
@Priority(Interceptor.Priority.PLATFORM_BEFORE + 300)
public class SerializableIsolationInterceptor {

    private static final String MARK = SerializableIsolationInterceptor.class.getName();

    @PersistenceContext(unitName = "IS2")
    EntityManager em;

    @Resource
    TransactionSynchronizationRegistry registry;

    @AroundInvoke
    public Object serializable(InvocationContext ctx) throws Exception {
        if (registry.getTransactionKey() == null)
            throw new IllegalStateException("@SerializableIsolation требует активной транзакции");
        if (registry.getResource(MARK) == null) {
            em.createNativeQuery("SET TRANSACTION ISOLATION LEVEL SERIALIZABLE").executeUpdate();
            registry.putResource(MARK, Boolean.TRUE);
        }
        return ctx.proceed();
    }
}
