CREATE TABLE refund_inquiry (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,adjustment_id bigint NOT NULL REFERENCES adjustment,
    opened_by bigint NOT NULL REFERENCES app_user,reason varchar(500) NOT NULL,created_at timestamptz NOT NULL DEFAULT now(),
    outcome varchar(16) CHECK(outcome IN ('NOT_RETURNED','RESUME')),reviewed_by bigint REFERENCES app_user,
    decision_reason varchar(500),decided_at timestamptz,CHECK(reviewed_by<>opened_by)
);
CREATE UNIQUE INDEX one_open_refund_inquiry ON refund_inquiry(adjustment_id) WHERE outcome IS NULL;
