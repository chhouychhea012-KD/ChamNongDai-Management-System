-- Infrastructure owns these catalogs. Application users can inspect but cannot change them.
CREATE VIEW protected_role_catalog(scope, code) AS VALUES
    ('PLATFORM', 'CLIENT'), ('PLATFORM', 'ADMIN'), ('PLATFORM', 'SUPER_ADMIN'),
    ('WORKSPACE', 'OWNER'), ('WORKSPACE', 'ADMIN'), ('WORKSPACE', 'MEMBER'),
    ('EVENT', 'OWNER'), ('EVENT', 'MANAGER'), ('EVENT', 'FINANCE'), ('EVENT', 'CASHIER'),
    ('EVENT', 'RECEPTION'), ('EVENT', 'VIEWER'), ('EVENT', 'FAMILY_MEMBER');

CREATE VIEW delegated_permission_catalog(scope, code) AS
    SELECT 'EVENT', code FROM event_read_permission
    UNION ALL VALUES ('WORKSPACE', 'family.history'),
                     ('PLATFORM', 'account.profile'), ('PLATFORM', 'directory.contact'),
                     ('PLATFORM', 'directory.export'), ('PLATFORM', 'audit.read'), ('PLATFORM', 'audit.export');
