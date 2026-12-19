-- Logo URLs for mobile alert cards. Resolution order: project.logoUrl → client.logoUrl
-- → app.default-logo-url (config). Full absolute URLs expected (CDN / S3 / etc.).
ALTER TABLE bt_client  ADD COLUMN logo_url VARCHAR(512) NULL;
ALTER TABLE bt_project ADD COLUMN logo_url VARCHAR(512) NULL;
