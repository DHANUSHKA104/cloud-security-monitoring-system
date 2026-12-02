-- ============================================================================
-- V10__seed_24h_shifts.sql: 24-Hour UTC Analyst Shift Coverage (90-Day Window)
-- Ensures Smart Routing and ACTION_AUTO_ASSIGN always have active candidates.
-- ============================================================================

DO $$
DECLARE
    v_alice_id UUID;
    v_bob_id UUID;
    v_admin_id UUID;
    v_day_utc TIMESTAMPTZ;
    d INT;
    s1 TIMESTAMPTZ;
    e1 TIMESTAMPTZ;
    s2 TIMESTAMPTZ;
    e2 TIMESTAMPTZ;
BEGIN
    SELECT id INTO v_alice_id FROM users WHERE email = 'alice.analyst@cloudsec.local' AND active = true LIMIT 1;
    SELECT id INTO v_bob_id FROM users WHERE email = 'bob.analyst@cloudsec.local' AND active = true LIMIT 1;
    SELECT id INTO v_admin_id FROM users WHERE role = 'ADMIN' AND active = true ORDER BY created_at LIMIT 1;

    -- Base midnight UTC for yesterday so every UTC hour of today through +90 days is covered
    v_day_utc := date_trunc('day', CURRENT_TIMESTAMP AT TIME ZONE 'UTC') AT TIME ZONE 'UTC' - INTERVAL '1 day';

    FOR d IN 0..91 LOOP
        IF v_alice_id IS NOT NULL THEN
            s1 := v_day_utc + (d * INTERVAL '1 day');
            e1 := s1 + INTERVAL '12 hours';
            IF NOT EXISTS (SELECT 1 FROM shifts WHERE user_id = v_alice_id AND starts_at < e1 AND ends_at > s1) THEN
                INSERT INTO shifts (user_id, starts_at, ends_at, created_by) VALUES (v_alice_id, s1, e1, v_admin_id);
            END IF;

            s2 := s1 + INTERVAL '12 hours';
            e2 := s2 + INTERVAL '12 hours';
            IF NOT EXISTS (SELECT 1 FROM shifts WHERE user_id = v_alice_id AND starts_at < e2 AND ends_at > s2) THEN
                INSERT INTO shifts (user_id, starts_at, ends_at, created_by) VALUES (v_alice_id, s2, e2, v_admin_id);
            END IF;
        END IF;

        IF v_bob_id IS NOT NULL THEN
            s1 := v_day_utc + (d * INTERVAL '1 day') + INTERVAL '4 hours';
            e1 := s1 + INTERVAL '12 hours';
            IF NOT EXISTS (SELECT 1 FROM shifts WHERE user_id = v_bob_id AND starts_at < e1 AND ends_at > s1) THEN
                INSERT INTO shifts (user_id, starts_at, ends_at, created_by) VALUES (v_bob_id, s1, e1, v_admin_id);
            END IF;

            s2 := s1 + INTERVAL '12 hours';
            e2 := s2 + INTERVAL '12 hours';
            IF NOT EXISTS (SELECT 1 FROM shifts WHERE user_id = v_bob_id AND starts_at < e2 AND ends_at > s2) THEN
                INSERT INTO shifts (user_id, starts_at, ends_at, created_by) VALUES (v_bob_id, s2, e2, v_admin_id);
            END IF;
        END IF;
    END LOOP;
END $$;
