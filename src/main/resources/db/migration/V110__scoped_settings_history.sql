CREATE TABLE display_setting_change (
    id bigserial PRIMARY KEY,
    scope varchar(10) NOT NULL CHECK(scope IN ('PLATFORM','WORKSPACE','EVENT','USER')),
    target bigint NOT NULL CHECK(target>=0 AND ((scope='PLATFORM')=(target=0))),
    setting varchar(16) NOT NULL CHECK(setting IN ('locale','timezone','date_style','number_style')),
    prior_value varchar(80), value varchar(80), effective_before varchar(80), effective_after varchar(80),
    operation varchar(10) NOT NULL CHECK(operation IN ('MIGRATED','SET','RESET')),
    actor bigint REFERENCES app_user, effective_at timestamptz NOT NULL DEFAULT now(),
    CHECK(actor IS NOT NULL OR operation='MIGRATED'),
    CHECK((operation='RESET')=(value IS NULL))
);
CREATE INDEX display_setting_lookup ON display_setting_change(scope,target,setting,id DESC);
CREATE TRIGGER preserve_display_setting BEFORE UPDATE OR DELETE ON display_setting_change
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();
-- Preserve known historical settings without inventing the identity or date of a prior edit.
INSERT INTO display_setting_change(scope,target,setting,value,operation)
SELECT 'PLATFORM',0,'locale',setting_value,'MIGRATED' FROM
    (SELECT setting_value FROM platform_setting_history WHERE setting_key='locale' ORDER BY id DESC LIMIT 1) p WHERE setting_value IS NOT NULL;
INSERT INTO display_setting_change(scope,target,setting,value,operation)
SELECT 'WORKSPACE',id,'locale',locale,'MIGRATED' FROM workspace;
INSERT INTO display_setting_change(scope,target,setting,value,operation)
SELECT 'EVENT',id,'locale',event_locale,'MIGRATED' FROM wedding;
INSERT INTO display_setting_change(scope,target,setting,value,operation)
SELECT 'USER',u.id,v.setting,v.value,'MIGRATED' FROM app_user u
CROSS JOIN LATERAL (VALUES ('locale',u.locale),('timezone',u.timezone),('date_style',u.date_style),('number_style',u.number_style)) v(setting,value);
CREATE VIEW current_display_setting AS
SELECT DISTINCT ON(scope,target,setting) scope,target,setting,value FROM display_setting_change ORDER BY scope,target,setting,id DESC;
CREATE FUNCTION inherited_display_value(request_scope text,request_target bigint,requested_key text) RETURNS text LANGUAGE sql STABLE AS $$
    SELECT coalesce((SELECT value FROM current_display_setting d WHERE d.setting=requested_key AND value IS NOT NULL AND
        ((d.scope='WORKSPACE' AND request_scope='EVENT' AND d.target=(SELECT workspace_id FROM wedding WHERE id=request_target))
            OR (d.scope='PLATFORM' AND request_scope<>'PLATFORM'))
        ORDER BY (d.scope='WORKSPACE') DESC LIMIT 1),
        CASE requested_key WHEN 'timezone' THEN 'Asia/Phnom_Penh' WHEN 'date_style' THEN 'ISO' WHEN 'number_style' THEN 'PLAIN' ELSE 'en' END)
$$;
