ALTER TABLE private_image DROP CONSTRAINT private_image_kind_check;
ALTER TABLE private_image ADD CHECK (kind IN ('PROFILE','QUOTE','EXPENSE','TASK','PAYMENT','ITEM','VARIANCE'));
