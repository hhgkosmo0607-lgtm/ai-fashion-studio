-- Analyses saved before 2026-11-05 (commit 9c3d236) stored boxes as [x0, y0, x1, y1]; the code now reads and writes
-- {"x0":…, "y0":…, "x1":…, "y1":…}. Old rows failed to load (HTTP 500 on analysis, styling and generation screens).
UPDATE garment_analyses
SET detection = jsonb_set(detection, '{garmentBox}', jsonb_build_object(
        'x0', detection -> 'garmentBox' -> 0, 'y0', detection -> 'garmentBox' -> 1,
        'x1', detection -> 'garmentBox' -> 2, 'y1', detection -> 'garmentBox' -> 3))
WHERE jsonb_typeof(detection -> 'garmentBox') = 'array';

UPDATE garment_analyses
SET detection = jsonb_set(detection, '{faceBoxes}', (
        SELECT coalesce(jsonb_agg(CASE WHEN jsonb_typeof(b) = 'array'
            THEN jsonb_build_object('x0', b -> 0, 'y0', b -> 1, 'x1', b -> 2, 'y1', b -> 3) ELSE b END), '[]'::jsonb)
        FROM jsonb_array_elements(detection -> 'faceBoxes') AS b))
WHERE jsonb_typeof(detection -> 'faceBoxes') = 'array';
