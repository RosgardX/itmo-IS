package com.rosgard.transaction;

import com.rosgard.exception.ConflictException;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.OptimisticLockException;
import jakarta.transaction.RollbackException;

import java.sql.SQLException;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.logging.Logger;

@ApplicationScoped
public class TxRetry {

    private static final Logger LOG = Logger.getLogger(TxRetry.class.getName());

    static final int ATTEMPTS = 20;
    private static final Set<String> RETRYABLE = Set.of("40001", "40P01");
    public static final String UNIQUE_VIOLATION = "23505";

    public <T> T call(Supplier<T> action) {
        return call(action, Set.of());
    }

    public <T> T call(Supplier<T> action, Set<String> extraStates) {
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (RuntimeException e) {
                if (!isConcurrencyFailure(e, extraStates)) throw e;
                if (attempt >= ATTEMPTS) {
                    LOG.warning("Транзакция не прошла после " + ATTEMPTS + " попыток: " + e);
                    throw new ConflictException("Не удалось выполнить операцию из-за одновременных изменений "
                            + "других пользователей. Повторите попытку");
                }
                LOG.fine("Повтор транзакции, попытка " + (attempt + 1) + ": " + e);
                pause(attempt);
            }
        }
    }

    static boolean isConcurrencyFailure(Throwable e, Set<String> extraStates) {
        int depth = 0;
        for (Throwable t = e; t != null && depth < 30; t = t.getCause(), depth++) {
            if (t instanceof SQLException sql) {
                for (SQLException s = sql; s != null; s = s.getNextException()) {
                    String state = s.getSQLState();
                    if (state != null && (RETRYABLE.contains(state) || extraStates.contains(state))) return true;
                }
            }
            if (t instanceof OptimisticLockException) return true;
            if (t instanceof RollbackException) return true;
            String msg = t.getMessage();
            if (msg != null && msg.contains("could not serialize access")) return true;
            if (t.getCause() == t) break;
        }
        return false;
    }

    private static void pause(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(5, Math.min(300, 20L * attempt + 10)));
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new ConflictException("Операция прервана");
        }
    }
}
