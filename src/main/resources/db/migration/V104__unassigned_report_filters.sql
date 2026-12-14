ALTER TABLE report_export_job
    ADD COLUMN ungrouped boolean NOT NULL DEFAULT false,
    ADD COLUMN unstationed boolean NOT NULL DEFAULT false;
