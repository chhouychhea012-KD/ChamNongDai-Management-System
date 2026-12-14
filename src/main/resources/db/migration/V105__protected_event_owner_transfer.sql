CREATE TABLE event_owner_transfer (
    id bigserial PRIMARY KEY,
    event_id bigint NOT NULL REFERENCES wedding,
    requested_by bigint NOT NULL REFERENCES app_user,
    recipient bigint NOT NULL REFERENCES app_user,
    recipient_role varchar(20) NOT NULL,
    reason varchar(240) NOT NULL,
    status varchar(10) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','ACCEPTED','DECLINED','REVOKED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL DEFAULT now()+interval '48 hours',
    decided_at timestamptz,
    CHECK(requested_by<>recipient)
);
CREATE UNIQUE INDEX event_one_pending_owner ON event_owner_transfer(event_id) WHERE status='PENDING';
