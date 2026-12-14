ALTER TABLE app_user
    ADD date_style text NOT NULL DEFAULT 'ISO' CHECK(date_style IN ('ISO','DMY','MDY')),
    ADD number_style text NOT NULL DEFAULT 'PLAIN' CHECK(number_style IN ('PLAIN','GROUPED','KHMER')),
    ADD large_text boolean NOT NULL DEFAULT false,
    ADD high_contrast boolean NOT NULL DEFAULT false,
    ADD reduced_motion boolean NOT NULL DEFAULT false;
