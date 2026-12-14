ALTER TABLE wedding ADD CONSTRAINT wedding_workspace_unique UNIQUE(workspace_id,id);
CREATE TABLE family_guest_link (
    workspace_id bigint NOT NULL, contact_id bigint NOT NULL, event_id bigint NOT NULL, guest_id bigint NOT NULL,
    linked_by bigint NOT NULL REFERENCES app_user, linked_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY(event_id,guest_id), FOREIGN KEY(workspace_id,contact_id) REFERENCES family_contact(workspace_id,id),
    FOREIGN KEY(workspace_id,event_id) REFERENCES wedding(workspace_id,id),
    FOREIGN KEY(event_id,guest_id) REFERENCES guest(event_id,id)
);
CREATE TABLE history_revision (
    id bigserial PRIMARY KEY,gift_id bigint NOT NULL REFERENCES historical_gift,actor_id bigint NOT NULL REFERENCES app_user,
    before_value jsonb NOT NULL,reason varchar(400) NOT NULL,changed_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER history_revision_immutable BEFORE UPDATE OR DELETE ON history_revision FOR EACH ROW EXECUTE FUNCTION deny_mutation();
ALTER TABLE gift_item ADD COLUMN category varchar(80) NOT NULL DEFAULT 'Other', ADD COLUMN quantity integer NOT NULL DEFAULT 1 CHECK(quantity BETWEEN 1 AND 10000),
    ADD COLUMN estimated_amount numeric(18,2), ADD COLUMN estimate_currency varchar(3),
    ADD COLUMN custody_status varchar(15) NOT NULL DEFAULT 'RECEIVED' CHECK(custody_status IN ('RECEIVED','STORED','HANDED_OVER','RETURNED')),
    ADD COLUMN location varchar(160),ADD COLUMN recipient varchar(160),ADD COLUMN updated_at timestamptz,
    ADD CHECK((estimated_amount IS NULL AND estimate_currency IS NULL) OR
        (estimated_amount IS NOT NULL AND estimated_amount>0 AND estimate_currency IS NOT NULL AND
         (estimate_currency='USD' OR (estimate_currency='KHR' AND estimated_amount=trunc(estimated_amount)))));
CREATE TABLE item_history (
    id bigserial PRIMARY KEY,item_id bigint NOT NULL REFERENCES gift_item,event_id bigint NOT NULL REFERENCES wedding,
    actor_id bigint NOT NULL REFERENCES app_user,before_status varchar(15) NOT NULL,after_status varchar(15) NOT NULL,
    reason varchar(240) NOT NULL,created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER item_history_immutable BEFORE UPDATE OR DELETE ON item_history FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE INDEX audit_event_page ON audit_log(event_id,id DESC);
