-- The user's own styling settings (work unit SR-11): how the cold feels to them and whether they wear thermal
-- underwear, both read by the rule engine as a shift of the apparent temperature. One row only; no row is NORMAL, false.

CREATE TABLE style_prefs (
    id                 SMALLINT     PRIMARY KEY CHECK (id = 1),
    cold_sensitivity   TEXT         NOT NULL CHECK (cold_sensitivity IN ('COLD', 'NORMAL', 'HEAT')),
    thermal_underwear  BOOLEAN      NOT NULL,
    updated_at         TIMESTAMPTZ  NOT NULL
);
