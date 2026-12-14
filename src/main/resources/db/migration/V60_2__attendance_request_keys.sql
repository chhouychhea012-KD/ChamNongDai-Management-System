CREATE TABLE attendance_request (
    event_id bigint NOT NULL,actor_id bigint NOT NULL REFERENCES app_user, request_key uuid NOT NULL,
    guest_id bigint NOT NULL,actual integer NOT NULL CHECK(actual BETWEEN 0 AND 10000),version bigint, reason varchar(240),
    PRIMARY KEY(event_id,actor_id,request_key),FOREIGN KEY(event_id,guest_id) REFERENCES guest(event_id,id)
);
