CREATE TABLE family_contact (
    id bigserial PRIMARY KEY, workspace_id bigint NOT NULL REFERENCES workspace, name varchar(160) NOT NULL,
    khmer_name varchar(160), phone varchar(40), relationship varchar(100), notes varchar(500),
    UNIQUE(workspace_id,id)
);
CREATE TABLE historical_gift (
    id bigserial PRIMARY KEY, workspace_id bigint NOT NULL, contact_id bigint NOT NULL,
    direction varchar(12) NOT NULL CHECK(direction IN ('HISTORICAL','OUTGOING')),
    occasion varchar(160) NOT NULL, gift_date date NOT NULL, currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR')),
    amount numeric(18,2) NOT NULL CHECK(amount>0 AND (currency='USD' OR amount=trunc(amount))),
    provenance varchar(240) NOT NULL, recorded_by bigint NOT NULL REFERENCES app_user,
    method varchar(12) NOT NULL CHECK(method IN ('CASH','BANK','QR','UNKNOWN')),
    archived boolean NOT NULL DEFAULT false, archive_reason varchar(400),
    FOREIGN KEY(workspace_id,contact_id) REFERENCES family_contact(workspace_id,id)
);
CREATE INDEX contact_history ON historical_gift(workspace_id,contact_id,gift_date,id);
CREATE TABLE plan_vendor (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, name varchar(160) NOT NULL,
    category varchar(80) NOT NULL, contact varchar(240), address varchar(240), UNIQUE(event_id,id)
);
CREATE TABLE budget_allocation (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, category varchar(80) NOT NULL,
    currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR')), amount numeric(18,2) NOT NULL
        CHECK(amount>0 AND (currency='USD' OR amount=trunc(amount))),
    reason varchar(400) NOT NULL, requested_by bigint NOT NULL REFERENCES app_user, reviewed_by bigint REFERENCES app_user,
    status varchar(10) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED')),
    created_at timestamptz NOT NULL DEFAULT now(), CHECK(reviewed_by<>requested_by)
);
CREATE TABLE plan_expense (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, vendor_id bigint,
    category varchar(80) NOT NULL, description varchar(240) NOT NULL, currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR')),
    amount numeric(18,2) NOT NULL CHECK(amount>0 AND (currency='USD' OR amount=trunc(amount))),
    due_date date, invoice varchar(120), requested_by bigint NOT NULL REFERENCES app_user, reviewed_by bigint REFERENCES app_user,
    status varchar(10) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED')),
    decision_note varchar(400), created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(event_id,id),
    FOREIGN KEY(event_id,vendor_id) REFERENCES plan_vendor(event_id,id), CHECK(requested_by<>reviewed_by)
);
CREATE TABLE expense_payment (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL, expense_id bigint NOT NULL,
    amount numeric(18,2) NOT NULL CHECK(amount>0), method varchar(10) NOT NULL CHECK(method IN ('CASH','BANK','QR')),
    reference varchar(120) NOT NULL, paid_by bigint NOT NULL REFERENCES app_user, paid_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY(event_id,expense_id) REFERENCES plan_expense(event_id,id), UNIQUE(event_id,expense_id,reference)
);
CREATE TRIGGER expense_payment_immutable BEFORE UPDATE OR DELETE ON expense_payment FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TABLE plan_task (
    id bigserial PRIMARY KEY, event_id bigint NOT NULL REFERENCES wedding, title varchar(160) NOT NULL, details varchar(500),
    assignee bigint NOT NULL REFERENCES app_user, due_date date NOT NULL,
    prerequisite bigint, priority varchar(10) NOT NULL CHECK(priority IN ('LOW','NORMAL','HIGH')),
    status varchar(15) NOT NULL DEFAULT 'TO_DO' CHECK(status IN ('TO_DO','IN_PROGRESS','DONE','BLOCKED')),
    created_by bigint NOT NULL REFERENCES app_user, UNIQUE(event_id,id),
    FOREIGN KEY(event_id,prerequisite) REFERENCES plan_task(event_id,id), CHECK(prerequisite<>id)
);
CREATE INDEX assigned_task ON plan_task(assignee,status,due_date);
CREATE TABLE user_notice (
    id bigserial PRIMARY KEY, recipient bigint NOT NULL REFERENCES app_user, event_id bigint REFERENCES wedding,
    message varchar(240) NOT NULL, read_at timestamptz, archived boolean NOT NULL DEFAULT false,
    source_key varchar(180) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(recipient,source_key)
);
CREATE INDEX inbox_page ON user_notice(recipient,archived,id DESC);
