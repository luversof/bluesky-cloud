-- Safe to run on a live DB: creates only what is missing (never drops - the DB is the source of truth, docs/adr/0001).
CREATE TABLE IF NOT EXISTS config_property (
	application VARCHAR(50) NOT NULL DEFAULT 'application',
	profile VARCHAR(50),
	label VARCHAR(50) NOT NULL DEFAULT 'master',
	property_key VARCHAR(256) NOT NULL,
	property_value VARCHAR(1024) NOT NULL
);

CREATE INDEX IF NOT EXISTS config_property_target_ix ON config_property (application, profile, label, property_key);

-- Bundles an application includes, in order: a later bundle wins (docs/design/config-admin.md section 2).
-- A bundle's own values are config_property rows whose application is the bundle name.
CREATE TABLE IF NOT EXISTS config_bundle (
	application VARCHAR(50) NOT NULL,
	bundle VARCHAR(50) NOT NULL,
	position INT NOT NULL,
	PRIMARY KEY (application, bundle)
);
