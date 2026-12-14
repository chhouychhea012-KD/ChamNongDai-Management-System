CREATE TABLE app_user (
 id BIGSERIAL PRIMARY KEY, email VARCHAR(254) NOT NULL UNIQUE, display_name VARCHAR(120) NOT NULL,
 password_hash VARCHAR(255) NOT NULL, role VARCHAR(20) NOT NULL CHECK (role IN ('SUPER_ADMIN','ADMIN','CLIENT')),
 enabled BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE wedding (
 id BIGSERIAL PRIMARY KEY, owner_id BIGINT NOT NULL REFERENCES app_user(id), name VARCHAR(160) NOT NULL,
 bride VARCHAR(120) NOT NULL, groom VARCHAR(120) NOT NULL, venue VARCHAR(240) NOT NULL, event_date DATE NOT NULL,
 fx NUMERIC(14,4) NOT NULL CHECK (fx>0), status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','ACTIVE','RECONCILING','COMPLETED','ARCHIVED','CANCELLED')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE event_member (event_id BIGINT REFERENCES wedding(id), user_id BIGINT REFERENCES app_user(id),
 role VARCHAR(20) NOT NULL CHECK(role IN ('MANAGER','FINANCE','CASHIER','RECEPTION','VIEWER')), PRIMARY KEY(event_id,user_id));
CREATE TABLE guest_group (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL REFERENCES wedding(id),name VARCHAR(120) NOT NULL,UNIQUE(event_id,name),UNIQUE(event_id,id));
CREATE TABLE guest (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL REFERENCES wedding(id),name VARCHAR(160) NOT NULL,
 phone VARCHAR(40), side VARCHAR(10) NOT NULL CHECK(side IN ('BRIDE','GROOM','SHARED')), group_id BIGINT,
 invited INT NOT NULL DEFAULT 1 CHECK(invited>=0), attended INT NOT NULL DEFAULT 0 CHECK(attended>=0), checked_in_at TIMESTAMPTZ,
 FOREIGN KEY(event_id,group_id) REFERENCES guest_group(event_id,id), UNIQUE(event_id,id));
CREATE TABLE station (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL REFERENCES wedding(id),name VARCHAR(120) NOT NULL,UNIQUE(event_id,name),UNIQUE(event_id,id));
CREATE TABLE cashier_shift (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL REFERENCES wedding(id),station_id BIGINT NOT NULL,user_id BIGINT NOT NULL REFERENCES app_user(id),
 status VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','REVIEW','CLOSED')),
 opening_usd NUMERIC(18,2) NOT NULL CHECK(opening_usd>=0),opening_khr NUMERIC(18,0) NOT NULL CHECK(opening_khr>=0),
 actual_usd NUMERIC(18,2),actual_khr NUMERIC(18,0),variance_usd NUMERIC(18,2),variance_khr NUMERIC(18,0),reason TEXT,reviewed_by BIGINT REFERENCES app_user(id),
 opened_at TIMESTAMPTZ DEFAULT now(),closed_at TIMESTAMPTZ, FOREIGN KEY(event_id,station_id) REFERENCES station(event_id,id),UNIQUE(event_id,id));
CREATE UNIQUE INDEX one_open_shift ON cashier_shift(event_id,user_id) WHERE status IN ('OPEN','REVIEW');
CREATE UNIQUE INDEX one_station_shift ON cashier_shift(event_id,station_id) WHERE status IN ('OPEN','REVIEW');
CREATE TABLE gift (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL REFERENCES wedding(id),guest_id BIGINT NOT NULL, giver_name VARCHAR(160) NOT NULL,
 side VARCHAR(10) NOT NULL CHECK(side IN ('BRIDE','GROOM','SHARED')),note VARCHAR(500),created_by BIGINT NOT NULL REFERENCES app_user(id),
 request_key UUID NOT NULL, created_at TIMESTAMPTZ DEFAULT now(),FOREIGN KEY(event_id,guest_id) REFERENCES guest(event_id,id),UNIQUE(event_id,request_key),UNIQUE(event_id,id));
CREATE TABLE payment (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL,gift_id BIGINT NOT NULL,shift_id BIGINT,
 method VARCHAR(10) NOT NULL CHECK(method IN ('CASH','BANK','QR')),currency VARCHAR(3) NOT NULL CHECK(currency IN ('USD','KHR')),
 amount NUMERIC(18,2) NOT NULL CHECK(amount>0 AND (currency='USD' OR amount=trunc(amount))),fx NUMERIC(14,4) NOT NULL CHECK(fx>0),
 status VARCHAR(12) NOT NULL CHECK(status IN ('PENDING','CONFIRMED','REJECTED')),reference VARCHAR(160),verified_by BIGINT REFERENCES app_user(id),
 FOREIGN KEY(event_id,gift_id) REFERENCES gift(event_id,id),FOREIGN KEY(event_id,shift_id) REFERENCES cashier_shift(event_id,id), UNIQUE(event_id,id),
 CHECK((method='CASH' AND shift_id IS NOT NULL) OR (method<>'CASH' AND reference IS NOT NULL)));
CREATE UNIQUE INDEX unique_bank_reference ON payment(event_id,lower(reference)) WHERE method<>'CASH' AND status<>'REJECTED';
CREATE TABLE gift_item (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL,gift_id BIGINT NOT NULL,description VARCHAR(240) NOT NULL,FOREIGN KEY(event_id,gift_id) REFERENCES gift(event_id,id));
CREATE TABLE adjustment (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL,payment_id BIGINT NOT NULL,kind VARCHAR(12) NOT NULL CHECK(kind IN ('CORRECTION','REFUND')),delta NUMERIC(18,2) NOT NULL CHECK(delta<>0),
 reason VARCHAR(500) NOT NULL,status VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPROVED','REJECTED')),requested_by BIGINT NOT NULL REFERENCES app_user(id), reviewed_by BIGINT REFERENCES app_user(id),refund_shift_id BIGINT,created_at TIMESTAMPTZ DEFAULT now(),
 FOREIGN KEY(event_id,payment_id) REFERENCES payment(event_id,id),FOREIGN KEY(event_id,refund_shift_id) REFERENCES cashier_shift(event_id,id));
CREATE UNIQUE INDEX one_pending_adjustment ON adjustment(payment_id) WHERE status='PENDING';
CREATE TABLE ledger_entry (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL,payment_id BIGINT NOT NULL,adjustment_id BIGINT REFERENCES adjustment(id),currency VARCHAR(3) NOT NULL,amount NUMERIC(18,2) NOT NULL CHECK(amount<>0),fx NUMERIC(14,4) NOT NULL CHECK(fx>0),kind VARCHAR(20) NOT NULL,created_at TIMESTAMPTZ DEFAULT now(),FOREIGN KEY(event_id,payment_id) REFERENCES payment(event_id,id));
CREATE UNIQUE INDEX one_receipt_posting ON ledger_entry(payment_id) WHERE adjustment_id IS NULL;
CREATE UNIQUE INDEX one_adjustment_posting ON ledger_entry(adjustment_id) WHERE adjustment_id IS NOT NULL;
CREATE TABLE cash_movement (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL,shift_id BIGINT NOT NULL,currency VARCHAR(3) NOT NULL CHECK(currency IN ('USD','KHR')),amount NUMERIC(18,2) NOT NULL CHECK(amount<>0),kind VARCHAR(30) NOT NULL,reference_id BIGINT,created_at TIMESTAMPTZ DEFAULT now(),FOREIGN KEY(event_id,shift_id) REFERENCES cashier_shift(event_id,id));
CREATE TABLE handover (id BIGSERIAL PRIMARY KEY,event_id BIGINT NOT NULL,shift_id BIGINT NOT NULL,currency VARCHAR(3) NOT NULL CHECK(currency IN ('USD','KHR')),amount NUMERIC(18,2) NOT NULL CHECK(amount>0),recipient VARCHAR(120) NOT NULL,requested_by BIGINT NOT NULL REFERENCES app_user(id),confirmed_by BIGINT REFERENCES app_user(id),status VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','CONFIRMED','REJECTED')),created_at TIMESTAMPTZ DEFAULT now(),FOREIGN KEY(event_id,shift_id) REFERENCES cashier_shift(event_id,id));
CREATE TABLE audit_log (id BIGSERIAL PRIMARY KEY,event_id BIGINT REFERENCES wedding(id),actor_id BIGINT REFERENCES app_user(id),action VARCHAR(60) NOT NULL,detail TEXT NOT NULL,created_at TIMESTAMPTZ DEFAULT now());
CREATE INDEX guest_search_event ON guest(event_id,lower(name));
CREATE INDEX gift_event ON gift(event_id,created_at DESC);
CREATE INDEX ledger_event ON ledger_entry(event_id,currency);
CREATE FUNCTION deny_mutation() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Append-only table'; END; $$;
CREATE TRIGGER ledger_immutable BEFORE UPDATE OR DELETE ON ledger_entry FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER movement_immutable BEFORE UPDATE OR DELETE ON cash_movement FOR EACH ROW EXECUTE FUNCTION deny_mutation();
CREATE TRIGGER audit_immutable BEFORE UPDATE OR DELETE ON audit_log FOR EACH ROW EXECUTE FUNCTION deny_mutation();
