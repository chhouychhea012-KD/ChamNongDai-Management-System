ALTER TABLE seating_table
    ADD side varchar(10) NOT NULL DEFAULT 'SHARED' CHECK (side IN ('BRIDE','GROOM','SHARED')),
    ADD vip boolean NOT NULL DEFAULT false;
