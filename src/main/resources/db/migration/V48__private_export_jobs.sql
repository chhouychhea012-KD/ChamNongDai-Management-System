CREATE TABLE report_export_job (
    id uuid PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,requested_by bigint NOT NULL REFERENCES app_user,
    query varchar(160) NOT NULL,side varchar(10) NOT NULL CHECK(side IN ('ALL','BRIDE','GROOM','SHARED')),
    status varchar(12) NOT NULL DEFAULT 'QUEUED' CHECK(status IN ('QUEUED','RUNNING','READY','FAILED','EXPIRED','DENIED')),
    attempt integer NOT NULL DEFAULT 0,available_at timestamptz NOT NULL DEFAULT now(),lease_until timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),expires_at timestamptz,rows_exported integer,workbook bytea
);
CREATE INDEX report_job_queue ON report_export_job(status,available_at,created_at);
CREATE INDEX report_job_owner ON report_export_job(event_id,requested_by,created_at DESC);
