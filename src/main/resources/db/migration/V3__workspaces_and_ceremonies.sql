CREATE TABLE workspace (
    id bigserial PRIMARY KEY,
    owner_id bigint NOT NULL REFERENCES app_user,
    name varchar(160) NOT NULL,
    kind varchar(12) NOT NULL CHECK (kind IN ('PERSONAL','FAMILY','BUSINESS')),
    locale varchar(2) NOT NULL DEFAULT 'en' CHECK (locale IN ('en','km')),
    currency varchar(3) NOT NULL DEFAULT 'USD' CHECK (currency IN ('USD','KHR')),
    archived boolean NOT NULL DEFAULT false,
    contact varchar(240), address varchar(400),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX personal_workspace ON workspace(owner_id) WHERE kind='PERSONAL';
CREATE TABLE workspace_member (
    workspace_id bigint NOT NULL REFERENCES workspace, user_id bigint NOT NULL REFERENCES app_user,
    role varchar(20) NOT NULL CHECK (role IN ('ADMIN','MEMBER')), family_history boolean NOT NULL DEFAULT false,
    PRIMARY KEY(workspace_id,user_id)
);
CREATE TABLE workspace_invite (
    id bigserial PRIMARY KEY, workspace_id bigint NOT NULL REFERENCES workspace, email varchar(254) NOT NULL,
    role varchar(20) NOT NULL CHECK (role IN ('ADMIN','MEMBER')), invited_by bigint NOT NULL REFERENCES app_user,
    expires_at timestamptz NOT NULL, status varchar(12) NOT NULL DEFAULT 'PENDING'
        CHECK(status IN ('PENDING','ACCEPTED','DECLINED','REVOKED'))
);
CREATE UNIQUE INDEX workspace_pending_invite ON workspace_invite(workspace_id,email) WHERE status='PENDING';
CREATE TABLE workspace_audit (
    id bigserial PRIMARY KEY, workspace_id bigint NOT NULL REFERENCES workspace, actor_id bigint NOT NULL REFERENCES app_user,
    action varchar(80) NOT NULL, target_id bigint NOT NULL, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER workspace_audit_immutable BEFORE UPDATE OR DELETE ON workspace_audit FOR EACH ROW EXECUTE FUNCTION deny_mutation();
INSERT INTO workspace(owner_id,name,kind) SELECT id,display_name,'PERSONAL' FROM app_user;
CREATE FUNCTION user_workspace() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO workspace(owner_id,name,kind) VALUES(NEW.id,NEW.display_name,'PERSONAL');
    RETURN NEW;
END $$;
CREATE TRIGGER personal_workspace_on_account AFTER INSERT ON app_user FOR EACH ROW EXECUTE FUNCTION user_workspace();
ALTER TABLE wedding ADD COLUMN workspace_id bigint REFERENCES workspace;
UPDATE wedding w SET workspace_id=s.id FROM workspace s WHERE s.owner_id=w.owner_id AND s.kind='PERSONAL';
ALTER TABLE wedding ALTER COLUMN workspace_id SET NOT NULL;
CREATE INDEX workspace_events ON wedding(workspace_id,event_date,id);
CREATE FUNCTION assign_personal_workspace() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.workspace_id IS NULL THEN
        SELECT id INTO STRICT NEW.workspace_id FROM workspace WHERE owner_id=NEW.owner_id AND kind='PERSONAL';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER wedding_workspace_default BEFORE INSERT ON wedding FOR EACH ROW EXECUTE FUNCTION assign_personal_workspace();
CREATE TABLE ceremony_type (
    code varchar(32) PRIMARY KEY, name_en varchar(100) NOT NULL, name_km varchar(100) NOT NULL,
    active boolean NOT NULL DEFAULT true
);
INSERT INTO ceremony_type(code,name_en,name_km) VALUES
    ('WEDDING','Wedding','អាពាហ៍ពិពាហ៍'),('ENGAGEMENT','Engagement','ពិធីភ្ជាប់ពាក្យ'),
    ('HOUSEWARMING','Housewarming','ពិធីឡើងផ្ទះ'),('BIRTHDAY','Birthday','ខួបកំណើត'),
    ('TRADITIONAL','Traditional ceremony','ពិធីប្រពៃណី'),('OTHER','Other ceremony','ពិធីផ្សេងៗ');
ALTER TABLE wedding ADD COLUMN ceremony_code varchar(32) NOT NULL DEFAULT 'WEDDING' REFERENCES ceremony_type,
    ADD COLUMN ceremony_label varchar(100) NOT NULL DEFAULT 'Wedding', ADD COLUMN host_name varchar(160),
    ADD COLUMN bride_km varchar(120), ADD COLUMN groom_km varchar(120), ADD COLUMN family_story varchar(1200);
ALTER TABLE event_member DROP CONSTRAINT event_member_role_check;
ALTER TABLE event_member ADD CHECK(role IN ('MANAGER','FINANCE','CASHIER','RECEPTION','VIEWER','FAMILY_MEMBER'));
