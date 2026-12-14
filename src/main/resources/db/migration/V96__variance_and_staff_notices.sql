CREATE FUNCTION enqueue_cash_variance() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO notice_outbox(event_id,recipient,source_key,message)
    SELECT NEW.event_id,r.uid,'variance-'||NEW.id,'A shift variance needs independent review.'
    FROM (SELECT owner_id AS uid FROM wedding WHERE id=NEW.event_id UNION
          SELECT user_id FROM event_member WHERE event_id=NEW.event_id AND role IN ('MANAGER','FINANCE')) r
    ON CONFLICT(recipient,source_key) DO NOTHING;
    RETURN NEW;
END $$;
CREATE TRIGGER shift_variance_notice AFTER UPDATE OF status ON cashier_shift FOR EACH ROW
    WHEN (NEW.status='REVIEW' AND (NEW.variance_usd<>0 OR NEW.variance_khr<>0))
    EXECUTE FUNCTION enqueue_cash_variance();

CREATE FUNCTION announce_staff_invitation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO user_notice(recipient,source_key,message)
    SELECT id,'staff-invitation-'||NEW.id,'You have a ceremony staff invitation. Check your invitation email.'
    FROM app_user WHERE lower(email)=lower(NEW.email) AND enabled AND verified_at IS NOT NULL
    ON CONFLICT(recipient,source_key) DO NOTHING;
    RETURN NEW;
END $$;
CREATE TRIGGER staff_invited_notice AFTER INSERT ON staff_invitation FOR EACH ROW
    WHEN (NEW.status='PENDING') EXECUTE FUNCTION announce_staff_invitation();
