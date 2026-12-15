-- Одна «транзакция создания» так, как её выполняет VehicleService.create:
-- 1) проверка правила «госрегистрация имени», 2) пауза (окно гонки), 3) вставка.
\set ON_ERROR_STOP on
BEGIN ISOLATION LEVEL :level;
SELECT count(*) AS same_name_registered FROM vehicle
 WHERE lower(name) = lower('Лада') AND type IN ('CAR', 'SUBMARINE') AND enginepower > 50;
SELECT pg_sleep(1);
INSERT INTO coordinates (x, y) VALUES (:x, 5) RETURNING id AS coord_id \gset
INSERT INTO vehicle (name, coordinates_id, type, enginepower, version)
VALUES ('Лада', :coord_id, 'CAR', 120, 1);
COMMIT;
