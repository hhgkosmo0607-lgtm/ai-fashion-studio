-- A photo on nearly every page (user 2026-11-19); follows Explainer.MAX_PHOTOS.
ALTER TABLE explainers DROP CONSTRAINT explainers_photos_check;
ALTER TABLE explainers ADD CONSTRAINT explainers_photos_check CHECK (photos BETWEEN 0 AND 16);
