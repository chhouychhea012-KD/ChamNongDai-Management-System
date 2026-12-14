ALTER TABLE staff_schedule ADD assigned_role varchar(20)
    CHECK (assigned_role IN ('OWNER','MANAGER','FINANCE','CASHIER','RECEPTION','VIEWER','FAMILY_MEMBER'));
