-- То же без проверки версии (как было в ЛР1): обновление «вслепую»
BEGIN ISOLATION LEVEL :level;
SELECT pg_sleep(:delay);
UPDATE vehicle SET enginepower = :power WHERE id = 1 RETURNING 'обновлено, enginepower=' || enginepower;
COMMIT;
