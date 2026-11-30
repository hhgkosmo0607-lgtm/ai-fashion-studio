-- The explainer carousel ends on a logo page (docs/CLOSET-ARCHIVE.md).
ALTER TABLE lookbook_slides DROP CONSTRAINT lookbook_slides_slide_type_check;
ALTER TABLE lookbook_slides ADD CONSTRAINT lookbook_slides_slide_type_check CHECK (slide_type IN (
    'COVER', 'OUTFIT', 'OUTFIT_DETAIL', 'COLOR_GUIDE', 'LAYERING_GUIDE', 'CLOSING',
    'EX_COVER', 'EX_DEFINITION', 'EX_DIAGRAM', 'EX_COMPARISON', 'EX_PHOTO', 'EX_CARE',
    'EX_STYLING_TIP', 'EX_ORIGIN', 'EX_MYTH', 'EX_CHECKLIST', 'EX_GLOSSARY', 'EX_SUMMARY', 'EX_CLOSING'));
