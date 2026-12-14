ALTER TABLE wedding ADD event_contact varchar(160);
CREATE TABLE ceremony_group_default (
    id bigserial PRIMARY KEY,ceremony_code varchar(32) NOT NULL REFERENCES ceremony_type,
    name_en varchar(120) NOT NULL,name_km varchar(120) NOT NULL,
    side varchar(10) NOT NULL CHECK(side IN ('BRIDE','GROOM','SHARED')),
    position integer NOT NULL CHECK(position BETWEEN 0 AND 999),active boolean NOT NULL DEFAULT true,
    UNIQUE(ceremony_code,name_en)
);
INSERT INTO ceremony_group_default(ceremony_code,name_en,name_km,side,position)
    SELECT code,'Family','គ្រួសារ','SHARED',10 FROM ceremony_type;
INSERT INTO ceremony_group_default(ceremony_code,name_en,name_km,side,position)
    SELECT code,'Friends','មិត្តភក្តិ','SHARED',20 FROM ceremony_type;
