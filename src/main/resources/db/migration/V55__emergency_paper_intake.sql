CREATE TABLE paper_intake (
    id bigserial PRIMARY KEY,event_id bigint NOT NULL REFERENCES wedding,
    paper_code varchar(80) NOT NULL,guest_id bigint NOT NULL REFERENCES guest,
    usd numeric(18,2) NOT NULL CHECK(usd>=0),khr numeric(18,0) NOT NULL CHECK(khr>=0),item varchar(240),
    recorded_fx numeric(18,4) NOT NULL CHECK(recorded_fx>0), transcriber bigint NOT NULL REFERENCES app_user,
    reviewer bigint REFERENCES app_user, decision_note varchar(400),
    state varchar(12) NOT NULL DEFAULT 'PENDING' CHECK(state IN ('PENDING','APPROVED','POSTED','DUPLICATE','REJECTED')),
    gift_id bigint REFERENCES gift, request_key uuid NOT NULL DEFAULT gen_random_uuid(), created_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE(event_id,paper_code), UNIQUE(request_key),CHECK(usd+khr>0 OR item IS NOT NULL),CHECK(transcriber<>reviewer)
);
CREATE INDEX paper_queue ON paper_intake(event_id,state,id);
