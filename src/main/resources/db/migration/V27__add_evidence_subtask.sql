ALTER TABLE story_evidences
    ADD COLUMN subtask_id UUID REFERENCES story_subtasks (id) ON DELETE SET NULL;

CREATE INDEX idx_story_evidences_subtask ON story_evidences (subtask_id, created_at);
