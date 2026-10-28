-- Existing-schema upgrade, PostgreSQL. Apply through your deployment migration process.
ALTER TABLE videos ADD COLUMN IF NOT EXISTS multipart_upload_id varchar(255);
ALTER TABLE videos ADD COLUMN IF NOT EXISTS upload_part_size bigint;
ALTER TABLE videos ADD COLUMN IF NOT EXISTS upload_completed boolean NOT NULL DEFAULT false;
ALTER TABLE videos ADD COLUMN IF NOT EXISTS processing_job_id uuid;
ALTER TABLE courses ADD COLUMN IF NOT EXISTS publish_when_ready boolean NOT NULL DEFAULT false;
ALTER TABLE lessons ADD COLUMN IF NOT EXISTS import_path varchar(500);
CREATE UNIQUE INDEX IF NOT EXISTS idx_lesson_import ON lessons(course_id, import_path);
CREATE TABLE IF NOT EXISTS video_jobs (
    id uuid PRIMARY KEY,
    video_id uuid NOT NULL,
    state varchar(20) NOT NULL,
    available_at timestamptz NOT NULL,
    published_at timestamptz,
    lease_until timestamptz,
    token uuid,
    attempts integer NOT NULL DEFAULT 0,
    error varchar(500)
);
CREATE INDEX IF NOT EXISTS idx_video_job_work ON video_jobs(state, available_at);
