CREATE TABLE shift_recovery (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL,shift_id bigint NOT NULL,
    requested_by bigint NOT NULL REFERENCES app_user,created_at timestamptz NOT NULL DEFAULT now(),
    expected_usd numeric NOT NULL,expected_khr numeric NOT NULL,actual_usd numeric NOT NULL CHECK(actual_usd>=0),
    actual_khr numeric NOT NULL CHECK(actual_khr>=0 AND actual_khr=trunc(actual_khr)),
    reason varchar(500) NOT NULL,custodian varchar(120) NOT NULL,
    prior_status varchar(12) NOT NULL CHECK(prior_status IN ('OPEN','REVIEW')),
    prior_recount boolean NOT NULL,status varchar(12) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED')),
    reviewed_by bigint REFERENCES app_user,reviewed_at timestamptz,decision_reason varchar(500),
    FOREIGN KEY(event_id,shift_id) REFERENCES cashier_shift(event_id,id),CHECK(reviewed_by<>requested_by)
);
CREATE UNIQUE INDEX one_pending_shift_recovery ON shift_recovery(shift_id) WHERE status='PENDING';
ALTER TABLE cashier_shift ADD COLUMN closing_custodian varchar(120);
ALTER TABLE adjustment ADD COLUMN prior_report_id bigint REFERENCES event_final_report;
CREATE UNIQUE INDEX one_pending_report_amendment ON adjustment(event_id) WHERE prior_report_id IS NOT NULL AND status='PENDING';
ALTER TABLE event_final_report ADD COLUMN prior_report_id bigint REFERENCES event_final_report,
    ADD COLUMN amendment_id bigint UNIQUE REFERENCES adjustment;
