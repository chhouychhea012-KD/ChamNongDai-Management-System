ALTER TABLE app_user ADD COLUMN name_km varchar(120),
 ADD COLUMN phone varchar(40), ADD COLUMN postal_address varchar(320),
 ADD COLUMN locale varchar(2) NOT NULL DEFAULT 'en' CHECK(locale IN ('en','km')),
 ADD COLUMN timezone varchar(64) NOT NULL DEFAULT 'Asia/Phnom_Penh',
 ADD COLUMN verified_at timestamptz,
 ADD COLUMN last_login timestamptz;

CREATE TABLE account_session (
 session_key uuid PRIMARY KEY, user_id bigint NOT NULL REFERENCES app_user(id),
 created_at timestamptz NOT NULL DEFAULT now(), revoked_at timestamptz,
 expires_at timestamptz NOT NULL DEFAULT now() + interval '12 hours'
);
CREATE INDEX account_session_user ON account_session(user_id,expires_at);
CREATE TABLE account_token (
 id bigserial PRIMARY KEY,user_id bigint NOT NULL REFERENCES app_user(id),
 purpose varchar(12) NOT NULL CHECK(purpose IN ('VERIFY','RESET','SETUP')),
 digest char(64) NOT NULL UNIQUE,created_at timestamptz NOT NULL DEFAULT now(),
 expires_at timestamptz NOT NULL, used_at timestamptz
);
CREATE INDEX account_token_user ON account_token(user_id,purpose,created_at DESC);
CREATE TABLE site_content (
 id bigserial PRIMARY KEY, page varchar(16) NOT NULL CHECK(page IN ('terms','privacy-policy','about','help','notice')),
 locale varchar(2) NOT NULL CHECK(locale IN ('en','km')), title varchar(180) NOT NULL,
 body text NOT NULL, author_id bigint NOT NULL REFERENCES app_user(id),
 created_at timestamptz NOT NULL DEFAULT now(), published_at timestamptz, published_by bigint REFERENCES app_user(id)
);
CREATE INDEX content_published ON site_content(page,locale,id DESC) WHERE published_at IS NOT NULL;
CREATE TABLE policy_acceptance (
 user_id bigint NOT NULL REFERENCES app_user(id), content_id bigint NOT NULL REFERENCES site_content(id),
 accepted_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(user_id,content_id)
);
CREATE TABLE support_ticket (
 id bigserial PRIMARY KEY, name varchar(120) NOT NULL, email varchar(254) NOT NULL,
 subject varchar(160) NOT NULL, message varchar(3000) NOT NULL, created_at timestamptz NOT NULL DEFAULT now(),
 status varchar(16) NOT NULL DEFAULT 'OPEN' CHECK(status IN ('OPEN','IN_PROGRESS','RESOLVED')),
 assigned_to bigint REFERENCES app_user(id)
);
CREATE INDEX support_queue ON support_ticket(status,id DESC);
CREATE TABLE support_note (
 id bigserial PRIMARY KEY,ticket_id bigint NOT NULL REFERENCES support_ticket(id),actor_id bigint NOT NULL REFERENCES app_user(id),
 body varchar(1200) NOT NULL,created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE plan_version (
 id bigserial PRIMARY KEY,code varchar(12) NOT NULL CHECK(code IN ('FREE','PERSONAL','PRO','BUSINESS')),
 price numeric(16,2) NOT NULL CHECK(price>=0),currency varchar(3) NOT NULL CHECK(currency IN ('USD','KHR')),
 period varchar(12) NOT NULL CHECK(period IN ('MONTH','YEAR','EVENT')),
 details varchar(1200) NOT NULL, event_limit integer NOT NULL CHECK(event_limit>=0),
 guest_limit integer NOT NULL CHECK(guest_limit>=0),staff_limit integer NOT NULL CHECK(staff_limit>=0),
 export_limit integer NOT NULL CHECK(export_limit>=0),author_id bigint NOT NULL REFERENCES app_user(id),
 created_at timestamptz NOT NULL DEFAULT now(), published_at timestamptz,retired_at timestamptz
);
CREATE UNIQUE INDEX plan_current ON plan_version(code) WHERE published_at IS NOT NULL AND retired_at IS NULL;

