-- Copy of the config server's config_property table (bluesky-cloud-config-server schema.sql) for tests.
CREATE TABLE IF NOT EXISTS config_property (
	application VARCHAR(50) NOT NULL DEFAULT 'application',
	profile VARCHAR(50),
	label VARCHAR(50) NOT NULL DEFAULT 'master',
	property_key VARCHAR(256) NOT NULL,
	property_value VARCHAR(1024) NOT NULL
);

-- Copy of the config server's config_bundle table.
CREATE TABLE IF NOT EXISTS config_bundle (
	application VARCHAR(50) NOT NULL,
	bundle VARCHAR(50) NOT NULL,
	position INT NOT NULL,
	PRIMARY KEY (application, bundle)
);
