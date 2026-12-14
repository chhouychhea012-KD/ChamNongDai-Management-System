CREATE TABLE platform_logo (
    id uuid PRIMARY KEY,
    content_type text NOT NULL CHECK (content_type IN ('image/jpeg','image/png')),
    content bytea NOT NULL CHECK (octet_length(content) BETWEEN 1 AND 1048576),
    uploaded_by bigint NOT NULL REFERENCES app_user(id),
    uploaded_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER platform_logo_immutable BEFORE UPDATE OR DELETE ON platform_logo
    FOR EACH ROW EXECUTE FUNCTION deny_mutation();

ALTER TABLE gift_receipt ADD COLUMN stationery text NOT NULL DEFAULT 'classic'
    CHECK (stationery IN ('classic','ruled','compact'));
ALTER TABLE invitation_page ADD COLUMN stationery text NOT NULL DEFAULT 'classic'
    CHECK (stationery IN ('classic','ruled','compact'));

CREATE FUNCTION snapshot_stationery() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.stationery := coalesce((SELECT setting_value FROM platform_setting_history
        WHERE setting_key='stationery' ORDER BY id DESC LIMIT 1),'classic');
    RETURN NEW;
END $$;
CREATE TRIGGER gift_receipt_stationery BEFORE INSERT ON gift_receipt
    FOR EACH ROW EXECUTE FUNCTION snapshot_stationery();
CREATE TRIGGER invitation_stationery BEFORE INSERT OR UPDATE OF version ON invitation_page
    FOR EACH ROW EXECUTE FUNCTION snapshot_stationery();
