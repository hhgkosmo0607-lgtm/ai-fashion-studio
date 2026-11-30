-- Where the closet weather is read for (work unit CL-10): a chosen city or the phone's coarse location. One row only,
-- no history. Coordinates keep one decimal (about 10 km): the exact place never leaves the phone.

CREATE TABLE weather_place (
    id          SMALLINT     PRIMARY KEY CHECK (id = 1),
    name        TEXT         NOT NULL CHECK (length(name) BETWEEN 1 AND 80),
    latitude    NUMERIC(4,1) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude   NUMERIC(4,1) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    source      TEXT         NOT NULL CHECK (source IN ('CITY', 'DEVICE')),
    updated_at  TIMESTAMPTZ  NOT NULL
);
