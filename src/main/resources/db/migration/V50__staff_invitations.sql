CREATE TABLE staff_invitation (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,email varchar(254) NOT NULL,
    role varchar(20) NOT NULL CHECK(role IN ('MANAGER','FINANCE','RECEPTION','CASHIER','VIEWER','FAMILY_MEMBER')),
    digest char(64) NOT NULL UNIQUE,expires_at timestamptz NOT NULL,status varchar(12) NOT NULL DEFAULT 'PENDING'
        CHECK(status IN ('PENDING','REVOKED','ACCEPTED','DECLINED')),issued_by bigint NOT NULL REFERENCES app_user
);
CREATE UNIQUE INDEX pending_staff_invitation ON staff_invitation(event_id,email) WHERE status='PENDING';
