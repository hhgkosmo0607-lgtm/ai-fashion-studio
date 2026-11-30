-- F11 photos (user decision 2026-11-11): each piece says how many PHOTO slides (generated images) it may use
ALTER TABLE explainers ADD COLUMN photos SMALLINT NOT NULL DEFAULT 0 CHECK (photos BETWEEN 0 AND 2);
