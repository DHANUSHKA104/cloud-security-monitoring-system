-- V11: Track event provenance/source on alerts for SIMULATED vs real host visibility
ALTER TABLE alerts ADD COLUMN IF NOT EXISTS source VARCHAR(50) NOT NULL DEFAULT 'AGENT';

UPDATE alerts a
SET source = 'SIMULATED'
WHERE EXISTS (
    SELECT 1
    FROM alert_evidence ae
    JOIN security_events se ON ae.event_id = se.id
    WHERE ae.alert_id = a.id
      AND UPPER(se.source) = 'SIMULATED'
);

CREATE INDEX IF NOT EXISTS idx_alerts_source ON alerts(source);
