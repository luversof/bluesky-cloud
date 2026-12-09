DROP TABLE IF EXISTS config_property;

CREATE TABLE config_property (
	application VARCHAR(50) NOT NULL DEFAULT 'application',
	profile VARCHAR(50),
	label VARCHAR(50) NOT NULL DEFAULT 'master',
	property_key VARCHAR(256) NOT NULL,
	property_value VARCHAR(1024) NOT NULL
);

CREATE INDEX config_property_target_ix ON config_property (application, profile, label, property_key);
