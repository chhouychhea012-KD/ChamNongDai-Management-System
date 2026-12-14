CREATE TABLE maintenance_window (
    id bigserial PRIMARY KEY, starts_at timestamptz NOT NULL, ends_at timestamptz NOT NULL CHECK(ends_at>starts_at),
    notice_en varchar(500) NOT NULL, notice_km varchar(500) NOT NULL, pause_registration boolean NOT NULL,
    created_by bigint NOT NULL REFERENCES app_user, created_at timestamptz NOT NULL DEFAULT now(),
    cancelled_by bigint REFERENCES app_user, cancelled_at timestamptz, CHECK((cancelled_at IS NULL)=(cancelled_by IS NULL))
);
CREATE INDEX maintenance_window_times ON maintenance_window(ends_at,starts_at) WHERE cancelled_at IS NULL;
