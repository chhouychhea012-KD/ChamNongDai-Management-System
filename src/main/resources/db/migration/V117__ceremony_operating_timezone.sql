CREATE FUNCTION ceremony_timezone(bigint) RETURNS text LANGUAGE sql STABLE AS $$
    SELECT coalesce((
        SELECT s.value FROM current_display_setting s JOIN wedding w ON w.id=$1
        WHERE s.setting='timezone' AND s.value IS NOT NULL AND (
            (s.scope='EVENT' AND s.target=w.id) OR (s.scope='WORKSPACE' AND s.target=w.workspace_id)
            OR (s.scope='PLATFORM' AND s.target=0))
        ORDER BY CASE s.scope WHEN 'EVENT' THEN 1 WHEN 'WORKSPACE' THEN 2 ELSE 3 END LIMIT 1
    ),'Asia/Phnom_Penh')
$$;
