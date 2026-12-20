-- Existing users get the "default" tenant and no groups. New users must name a tenant.
ALTER TABLE app_users ADD COLUMN tenant VARCHAR(255) NOT NULL DEFAULT 'default';
ALTER TABLE app_users ALTER COLUMN tenant DROP DEFAULT;
ALTER TABLE app_users ADD COLUMN access_groups TEXT[] NOT NULL DEFAULT '{}';
