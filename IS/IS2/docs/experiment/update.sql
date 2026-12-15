-- Два администратора меняют один объект, оба видели версию 1 (так пишет EclipseLink с @Version)
BEGIN ISOLATION LEVEL :level;
SELECT pg_sleep(:delay);
UPDATE vehicle SET enginepower = :power, version = version + 1 WHERE id = 1 AND version = 1 RETURNING 'обновлено, новая версия ' || version;
COMMIT;
