-- Whether the file already went through the conversion to WebP (converted or kept as it was).
-- Files stored before the conversion existed are converted later by the nightly maintenance.
ALTER TABLE story_evidences ADD COLUMN optimized BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE story_evidences SET optimized = TRUE WHERE content_type = 'image/webp';

CREATE INDEX idx_story_evidences_not_optimized ON story_evidences (id) WHERE NOT optimized;
