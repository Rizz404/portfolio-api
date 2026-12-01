ALTER TABLE projects
  ADD COLUMN pinned BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN pinned_at TIMESTAMPTZ;

CREATE INDEX idx_projects_pinned ON projects (pinned, pinned_at DESC);
