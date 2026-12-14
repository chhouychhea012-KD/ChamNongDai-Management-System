ALTER TABLE guest ADD COLUMN archived boolean NOT NULL DEFAULT false,
                  ADD COLUMN attendance_version bigint NOT NULL DEFAULT 0;

CREATE TABLE attendance_history (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL, guest_id bigint NOT NULL,
    actor_id bigint NOT NULL REFERENCES app_user, before_count int NOT NULL, after_count int NOT NULL,
    reason varchar(240), created_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (event_id, guest_id) REFERENCES guest(event_id,id)
);
CREATE INDEX attendance_history_guest ON attendance_history(event_id,guest_id,id DESC);

CREATE TABLE invitation_page (
    event_id bigint PRIMARY KEY REFERENCES wedding, version int NOT NULL DEFAULT 1,
    published boolean NOT NULL, heading varchar(160) NOT NULL, message varchar(1500) NOT NULL,
    venue varchar(240) NOT NULL, scheduled date NOT NULL, deadline date NOT NULL,
    CHECK (deadline <= scheduled)
);
CREATE TABLE personal_invitation (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES invitation_page, guest_id bigint NOT NULL,
    page_version int NOT NULL, token_digest char(64) NOT NULL UNIQUE, revoked boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now(), expires_at timestamptz NOT NULL,
    response varchar(9) NOT NULL DEFAULT 'PENDING' CHECK (response IN ('PENDING','ACCEPTED','DECLINED','CANCELLED')),
    party_count int NOT NULL DEFAULT 0 CHECK (party_count >= 0), note varchar(300),
    FOREIGN KEY (event_id,guest_id) REFERENCES guest(event_id,id), UNIQUE(event_id,guest_id)
);
CREATE TABLE rsvp_history (
    id bigserial PRIMARY KEY, invitation_id bigint NOT NULL REFERENCES personal_invitation,
    actor_id bigint REFERENCES app_user, response varchar(9) NOT NULL, party_count int NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE seating_table (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, name varchar(80) NOT NULL,
    capacity int NOT NULL CHECK (capacity BETWEEN 1 AND 1000), zone varchar(80),
    UNIQUE(event_id,id)
);
CREATE UNIQUE INDEX seating_table_name ON seating_table(event_id,lower(name));
CREATE TABLE seat_assignment (
    event_id bigint NOT NULL, guest_id bigint NOT NULL, table_id bigint NOT NULL,
    seats int NOT NULL CHECK (seats BETWEEN 1 AND 1000), PRIMARY KEY(event_id,guest_id),
    FOREIGN KEY(event_id,table_id) REFERENCES seating_table(event_id,id),
    FOREIGN KEY(event_id,guest_id) REFERENCES guest(event_id,id)
);
CREATE INDEX seat_assignment_by_table ON seat_assignment(event_id,table_id);
CREATE TABLE guest_import (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding,
    actor_id bigint NOT NULL REFERENCES app_user, created_at timestamptz NOT NULL DEFAULT now(),
    committed_at timestamptz, created_count int, UNIQUE(event_id,id)
);
CREATE TABLE guest_import_row (
    job_id bigint NOT NULL REFERENCES guest_import ON DELETE CASCADE, line int NOT NULL,
    name varchar(160), phone varchar(40), side varchar(10), invited int, issue varchar(240),
    PRIMARY KEY(job_id,line)
);
