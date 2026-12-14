ALTER TABLE notice_delivery
    DROP CONSTRAINT notice_delivery_status_check,
    ADD CHECK (status IN ('QUEUED','UNAVAILABLE','RETRY_WAIT','SENDING','SENT','DEAD_LETTER','DISABLED')),
    ADD delivery_key uuid NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    ADD claim_key uuid,
    ADD retry_count integer NOT NULL DEFAULT 0 CHECK (retry_count>=0);
