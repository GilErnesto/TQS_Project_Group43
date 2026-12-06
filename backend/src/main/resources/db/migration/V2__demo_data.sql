INSERT INTO client (id, name, type, commission_pct, sla_availability_target_pct, sla_ticket_target_pct) VALUES
    ('11111111-1111-1111-1111-111111111111', 'Demo Municipality', 'MUNICIPALITY', 10.00, 95.00, 90.00),
    ('22222222-2222-2222-2222-222222222222', 'Demo Tourism Company', 'TOURISM_COMPANY', 12.00, 90.00, 90.00);

INSERT INTO hub (id, code, client_id, name, location, capacity) VALUES
    ('33333333-3333-3333-3333-333333333301', 'HUB-01', '11111111-1111-1111-1111-111111111111', 'Demo Hub 1',
     ST_SetSRID(ST_MakePoint(-8.6538, 40.6405), 4326), 60);

INSERT INTO rule_set (id, client_id, max_duration_min, overtime_rate_per_min, no_show_fee, valid_from) VALUES
    ('44444444-4444-4444-4444-444444444401', '11111111-1111-1111-1111-111111111111', 120, 0.40, 4.00, '2026-01-01T00:00:00Z'),
    ('44444444-4444-4444-4444-444444444402', '22222222-2222-2222-2222-222222222222', 120, 0.40, 4.00, '2026-01-01T00:00:00Z');

INSERT INTO tariff (rule_set_id, vehicle_type, user_profile, price_per_min)
SELECT r.id, t.vehicle_type, p.user_profile, 0.15
FROM rule_set r
CROSS JOIN (VALUES ('E_BIKE'), ('E_SCOOTER')) AS t (vehicle_type)
CROSS JOIN (VALUES ('TOURIST'), ('RESIDENT')) AS p (user_profile);

INSERT INTO vehicle_permission (rule_set_id, vehicle_type, user_profile)
SELECT r.id, t.vehicle_type, p.user_profile
FROM rule_set r
CROSS JOIN (VALUES ('E_BIKE'), ('E_SCOOTER')) AS t (vehicle_type)
CROSS JOIN (VALUES ('TOURIST'), ('RESIDENT')) AS p (user_profile);

INSERT INTO vehicle (id, code, client_id, hub_id, type, model, state, battery_percent)
SELECT gen_random_uuid(), 'EB-' || lpad(n::text, 3, '0'), '11111111-1111-1111-1111-111111111111',
       '33333333-3333-3333-3333-333333333301', 'E_BIKE', 'Demo e-bike', 'AVAILABLE', 100
FROM generate_series(1, 50) AS n;
