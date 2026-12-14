\set ON_ERROR_STOP on
\getenv app_password APP_DB_PASSWORD
CREATE ROLE chamnongdai LOGIN PASSWORD :'app_password' NOSUPERUSER NOCREATEDB NOCREATEROLE;
ALTER DATABASE chamnongdai OWNER TO chamnongdai;
