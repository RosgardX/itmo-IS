-- Таблицы в том виде, в каком их создаёт EclipseLink для сущностей ЛР2 (без лишних колонок)
SET client_min_messages = warning;
DROP TABLE IF EXISTS vehicle, coordinates;
CREATE TABLE coordinates (
    id serial PRIMARY KEY,
    x double precision NOT NULL CHECK (x > -415),
    y real NOT NULL CHECK (y <= 663)
);
CREATE TABLE vehicle (
    id bigserial PRIMARY KEY CHECK (id > 0),
    name varchar(255) NOT NULL CHECK (trim(name) <> ''),
    coordinates_id integer NOT NULL REFERENCES coordinates (id),
    type varchar(255) NOT NULL,
    enginepower integer NOT NULL CHECK (enginepower > 0),
    version integer NOT NULL
);
INSERT INTO coordinates (x, y) VALUES (1, 1);
INSERT INTO vehicle (name, coordinates_id, type, enginepower, version) VALUES ('Шевроле', 1, 'CAR', 100, 1);
