-- Preserve the original evidence for entries whose target type or reason was never recorded.
ALTER TABLE workspace_audit ADD COLUMN target_type varchar(48), ADD COLUMN change_reason varchar(500);
