CREATE TABLE IF NOT EXISTS model_version (
  id VARCHAR(36) PRIMARY KEY,
  title VARCHAR(200) NOT NULL,
  created_at VARCHAR(40) NOT NULL,
  model_json TEXT NOT NULL,
  report_json TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS version_created_idx ON model_version(created_at);
CREATE TABLE IF NOT EXISTS verification_finding (
  version_id VARCHAR(36) NOT NULL REFERENCES model_version(id) ON DELETE CASCADE,
  finding_index INT NOT NULL,
  finding_type VARCHAR(64) NOT NULL,
  state_id VARCHAR(64) NOT NULL,
  detail TEXT NOT NULL,
  initial_json TEXT NOT NULL,
  rules_json TEXT NOT NULL,
  PRIMARY KEY(version_id,finding_index)
);
CREATE INDEX IF NOT EXISTS finding_type_idx ON verification_finding(finding_type);
CREATE TABLE IF NOT EXISTS witness_step (
  version_id VARCHAR(36) NOT NULL,
  finding_index INT NOT NULL,
  step_index INT NOT NULL,
  state_id VARCHAR(64) NOT NULL,
  action_id TEXT NOT NULL,
  values_json TEXT NOT NULL,
  rules_json TEXT NOT NULL,
  PRIMARY KEY(version_id,finding_index,step_index),
  FOREIGN KEY(version_id,finding_index) REFERENCES verification_finding(version_id,finding_index) ON DELETE CASCADE
);
