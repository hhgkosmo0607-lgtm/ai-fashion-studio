-- A look at the photos of a piece made without asking back (docs/TRACKS.md §7): PASS, FAIL (with a short reason),
-- or UNCHECKED when the check itself could not be done. NULL = not looked at; a person choosing photos needs none.
ALTER TABLE explainer_images ADD COLUMN quality TEXT CHECK (quality IN ('PASS', 'FAIL', 'UNCHECKED'));
ALTER TABLE explainer_images ADD COLUMN quality_note TEXT;

ALTER TABLE generation_jobs DROP CONSTRAINT generation_jobs_job_type_check;
ALTER TABLE generation_jobs ADD CONSTRAINT generation_jobs_job_type_check CHECK (job_type IN (
    'ANALYZE_GARMENT', 'SUGGEST_OUTFITS', 'GENERATE_MODEL_REF', 'GENERATE_OUTFIT_IMAGE',
    'GENERATE_COVER', 'GENERATE_FLATLAY', 'EVALUATE_ASSET', 'RENDER_CAROUSEL', 'RENDER_REEL', 'READ_SIZE_CHART',
    'WRITE_EXPLAINER', 'VERIFY_EXPLAINER', 'GENERATE_EXPLAINER_IMAGE', 'TRANSLATE_EXPLAINER', 'PUBLISH_INSTAGRAM',
    'CHECK_EXPLAINER_IMAGES', 'SUGGEST_TOPICS'));
