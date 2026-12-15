-- Правило «парковочное место»: две разные машины ставятся в одну и ту же точку (50; 50)
\set ON_ERROR_STOP on
BEGIN ISOLATION LEVEL :level;
SELECT count(*) AS cars_at_point FROM vehicle v JOIN coordinates c ON c.id = v.coordinates_id
 WHERE v.type = 'CAR' AND c.x = 50 AND c.y = 50;
SELECT pg_sleep(1);
INSERT INTO coordinates (x, y) VALUES (50, 50) RETURNING id AS coord_id \gset
INSERT INTO vehicle (name, coordinates_id, type, enginepower, version)
VALUES (:'name', :coord_id, 'CAR', 10, 1);
COMMIT;
