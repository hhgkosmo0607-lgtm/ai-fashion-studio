ALTER TABLE lookbook_slides ADD COLUMN explainer_id UUID REFERENCES explainers (id);
ALTER TABLE lookbook_slides ALTER COLUMN lookbook_id DROP NOT NULL;
ALTER TABLE lookbook_slides ADD CONSTRAINT lookbook_slides_owner_xor
    CHECK ((lookbook_id IS NOT NULL) <> (explainer_id IS NOT NULL));
CREATE UNIQUE INDEX lookbook_slides_explainer_position_uq
    ON lookbook_slides (explainer_id, format, position) WHERE explainer_id IS NOT NULL;
ALTER TABLE lookbook_slides DROP CONSTRAINT lookbook_slides_slide_type_check;
ALTER TABLE lookbook_slides ADD CONSTRAINT lookbook_slides_slide_type_check CHECK (slide_type IN (
    'COVER', 'OUTFIT', 'OUTFIT_DETAIL', 'COLOR_GUIDE', 'LAYERING_GUIDE', 'CLOSING',
    'EX_COVER', 'EX_DEFINITION', 'EX_DIAGRAM', 'EX_COMPARISON', 'EX_PHOTO', 'EX_CARE',
    'EX_STYLING_TIP', 'EX_ORIGIN', 'EX_MYTH', 'EX_CHECKLIST', 'EX_GLOSSARY', 'EX_SUMMARY'));

ALTER TABLE media_exports ADD COLUMN explainer_id UUID REFERENCES explainers (id);
ALTER TABLE media_exports ALTER COLUMN lookbook_id DROP NOT NULL;
ALTER TABLE media_exports ADD CONSTRAINT media_exports_owner_xor
    CHECK ((lookbook_id IS NOT NULL) <> (explainer_id IS NOT NULL));
CREATE INDEX media_exports_explainer_idx ON media_exports (explainer_id, kind, created_at DESC);
