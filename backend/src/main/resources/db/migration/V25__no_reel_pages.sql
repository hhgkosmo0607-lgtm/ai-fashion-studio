-- The reel is the 4:5 carousel pages played as a video (2026-11-20), so 9:16 pages are no longer composed or read.
-- They are derived from the same data as the 4:5 pages and no export uses them.
DELETE FROM lookbook_slides WHERE format = 'REEL_9x16';
ALTER TABLE lookbook_slides DROP CONSTRAINT lookbook_slides_format_check;
ALTER TABLE lookbook_slides ADD CONSTRAINT lookbook_slides_format_check CHECK (format = 'CAROUSEL_4x5');
