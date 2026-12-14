-- Prior count records and controlled-close submissions keep their original amount-only representation.
ALTER TABLE shift_count ADD COLUMN usd_notes jsonb, ADD COLUMN khr_notes jsonb,
    ADD COLUMN usd_other numeric, ADD COLUMN khr_other numeric;

CREATE FUNCTION counted_note_value(notes jsonb, denominations integer[]) RETURNS numeric
LANGUAGE plpgsql IMMUTABLE STRICT AS $$
DECLARE note record; total numeric := 0;
BEGIN
    IF jsonb_typeof(notes) <> 'object' THEN RETURN -1; END IF;
    FOR note IN SELECT * FROM jsonb_each(notes) LOOP
        IF NOT note.key = ANY(denominations::text[]) OR jsonb_typeof(note.value) <> 'number'
            OR note.value::text !~ '^[0-9]{1,6}$' THEN RETURN -1; END IF;
        total := total + note.key::numeric * note.value::text::numeric;
    END LOOP;
    RETURN total;
END;
$$;
ALTER TABLE shift_count ADD CONSTRAINT shift_note_arithmetic CHECK (
    num_nonnulls(usd_notes,khr_notes,usd_other,khr_other)=0 OR (
    num_nonnulls(usd_notes,khr_notes,usd_other,khr_other)=4
    AND usd_other BETWEEN 0 AND actual_usd AND khr_other BETWEEN 0 AND actual_khr
    AND usd_other=round(usd_other,2) AND khr_other=round(khr_other,0)
    AND counted_note_value(usd_notes,ARRAY[1,2,5,10,20,50,100])=actual_usd-usd_other
    AND counted_note_value(khr_notes,ARRAY[50,100,200,500,1000,2000,5000,10000,15000,20000,30000,50000,100000,200000])=actual_khr-khr_other));
