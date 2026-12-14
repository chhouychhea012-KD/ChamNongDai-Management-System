CREATE TABLE billing_promotion (
 id bigserial PRIMARY KEY, code varchar(40) UNIQUE NOT NULL,plan_id bigint NOT NULL REFERENCES plan_version,
 discount integer NOT NULL CHECK(discount BETWEEN 1 AND 100), expires_at date NOT NULL,
 max_uses integer NOT NULL CHECK(max_uses>0),created_by bigint NOT NULL REFERENCES app_user
);
CREATE TABLE billing_invoice (
 id bigserial PRIMARY KEY,workspace_id bigint NOT NULL REFERENCES workspace,plan_id bigint NOT NULL REFERENCES plan_version,
 request_key uuid NOT NULL,consented_by bigint NOT NULL REFERENCES app_user,created_at timestamptz NOT NULL DEFAULT now(),
 currency varchar(3) NOT NULL,subtotal numeric(16,2) NOT NULL CHECK(subtotal>=0),
 total numeric(16,2) NOT NULL CHECK(total BETWEEN 0 AND subtotal), promotion_id bigint REFERENCES billing_promotion,
 status varchar(12) NOT NULL CHECK(status IN ('OPEN','PAID','VOID')), UNIQUE(workspace_id,request_key)
);
CREATE UNIQUE INDEX one_open_invoice ON billing_invoice(workspace_id) WHERE status='OPEN';
CREATE TABLE billing_payment (
 id bigserial PRIMARY KEY,invoice_id bigint NOT NULL UNIQUE REFERENCES billing_invoice,
 amount numeric(16,2) NOT NULL CHECK(amount>0),currency varchar(3) NOT NULL,
 reference varchar(160) NOT NULL,verified_by bigint NOT NULL REFERENCES app_user,created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX actual_billing_transfer ON billing_payment(lower(reference));
CREATE TRIGGER billing_payment_immutable BEFORE UPDATE OR DELETE ON billing_payment FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TABLE promotion_redemption (
 promotion_id bigint NOT NULL REFERENCES billing_promotion,workspace_id bigint NOT NULL REFERENCES workspace,
 invoice_id bigint NOT NULL UNIQUE REFERENCES billing_invoice,PRIMARY KEY(promotion_id,workspace_id)
);
CREATE TABLE workspace_subscription (
 workspace_id bigint PRIMARY KEY REFERENCES workspace,plan_id bigint NOT NULL REFERENCES plan_version,
 invoice_id bigint NOT NULL REFERENCES billing_invoice,status varchar(12) NOT NULL CHECK(status IN ('TRIAL','ACTIVE','CANCELLED','PAST_DUE','EXPIRED')),
 starts_at timestamptz NOT NULL, ends_at timestamptz,cancelled_at timestamptz
);
CREATE FUNCTION enforce_workspace_plan() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE space bigint; event_state text; plan record; used bigint; cap integer;
BEGIN
 IF TG_TABLE_NAME='wedding' THEN
    space:=NEW.workspace_id;
 ELSE
    SELECT workspace_id,status INTO space,event_state FROM wedding WHERE id=NEW.event_id;
 END IF;
 PERFORM id FROM workspace WHERE id=space FOR UPDATE;
 SELECT p.*,s.status,s.starts_at,s.ends_at INTO plan FROM workspace_subscription s
 JOIN plan_version p ON p.id=s.plan_id WHERE s.workspace_id=space;
 IF NOT FOUND THEN RETURN NEW; END IF;
 -- Preserve active venue operations and archived downloads when a subscription ends.
 IF event_state IN ('ACTIVE','RECONCILING','COMPLETED','ARCHIVED') THEN RETURN NEW; END IF;
 IF plan.status NOT IN ('TRIAL','ACTIVE') OR plan.ends_at<=now() THEN
    RAISE EXCEPTION 'Subscription is inactive' USING ERRCODE='23514',CONSTRAINT='plan_entitlement';
 END IF;
 IF TG_TABLE_NAME='wedding' THEN
    cap:=plan.event_limit;
    SELECT count(*) INTO used FROM wedding WHERE workspace_id=space AND status NOT IN ('ARCHIVED','CANCELLED');
 ELSIF TG_TABLE_NAME='guest' THEN
    cap:=plan.guest_limit;
    SELECT count(*) INTO used FROM guest WHERE event_id=NEW.event_id AND NOT archived;
 ELSIF TG_TABLE_NAME='event_member' THEN
    IF EXISTS(SELECT 1 FROM event_member WHERE event_id=NEW.event_id AND user_id=NEW.user_id) THEN RETURN NEW; END IF;
    cap:=plan.staff_limit;
    SELECT count(*) INTO used FROM event_member WHERE event_id=NEW.event_id;
 ELSE
    cap:=plan.export_limit;
    SELECT count(*) INTO used FROM audit_log a JOIN wedding w ON w.id=a.event_id
      WHERE w.workspace_id=space AND a.action LIKE '%EXPORTED' AND a.created_at>=now()-interval '30 days';
 END IF;
 IF used>=cap THEN RAISE EXCEPTION 'Plan limit reached' USING ERRCODE='23514',CONSTRAINT='plan_entitlement'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER zz_billing_event BEFORE INSERT ON wedding FOR EACH ROW EXECUTE FUNCTION enforce_workspace_plan();
CREATE TRIGGER billing_guest BEFORE INSERT ON guest FOR EACH ROW EXECUTE FUNCTION enforce_workspace_plan();
CREATE TRIGGER billing_staff BEFORE INSERT ON event_member FOR EACH ROW EXECUTE FUNCTION enforce_workspace_plan();
CREATE TRIGGER billing_export BEFORE INSERT ON audit_log FOR EACH ROW WHEN (NEW.event_id IS NOT NULL AND NEW.action LIKE '%EXPORTED') EXECUTE FUNCTION enforce_workspace_plan();

