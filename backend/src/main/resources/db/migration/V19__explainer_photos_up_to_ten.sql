-- Image-led pieces carry up to ten generated photos (docs/CLOSET-ARCHIVE.md §9); V15 allowed two.
-- Must match Explainer.MAX_PHOTOS (ExplainerRepositoryIntegrationTest saves a piece at the maximum).
ALTER TABLE explainers DROP CONSTRAINT explainers_photos_check;
ALTER TABLE explainers ADD CONSTRAINT explainers_photos_check CHECK (photos BETWEEN 0 AND 10);
