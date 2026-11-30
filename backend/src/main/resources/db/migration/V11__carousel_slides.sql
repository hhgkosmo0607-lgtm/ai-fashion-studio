ALTER TABLE lookbook_slides DROP CONSTRAINT lookbook_slides_position_check;
ALTER TABLE lookbook_slides ADD CONSTRAINT lookbook_slides_position_check CHECK (position BETWEEN 1 AND 20);

ALTER TABLE lookbook_slides DROP CONSTRAINT lookbook_slides_slide_type_check;
ALTER TABLE lookbook_slides ADD CONSTRAINT lookbook_slides_slide_type_check
    CHECK (slide_type IN ('COVER', 'OUTFIT', 'OUTFIT_DETAIL', 'COLOR_GUIDE', 'LAYERING_GUIDE', 'CLOSING'));
