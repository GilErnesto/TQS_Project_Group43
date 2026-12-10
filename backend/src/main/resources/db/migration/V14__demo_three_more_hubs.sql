-- Demo hubs in three villages of Aguiar; the positions are approximate.
INSERT INTO hub (id, code, client_id, name, location, capacity) VALUES
    ('33333333-3333-3333-3333-333333333303', 'HUB-03', '11111111-1111-1111-1111-111111111111', 'Bornes de Aguiar',
     ST_SetSRID(ST_MakePoint(-7.69, 41.475), 4326), 20),
    ('33333333-3333-3333-3333-333333333304', 'HUB-04', '11111111-1111-1111-1111-111111111111', 'Sabroso de Aguiar',
     ST_SetSRID(ST_MakePoint(-7.54, 41.45), 4326), 20),
    ('33333333-3333-3333-3333-333333333305', 'HUB-05', '11111111-1111-1111-1111-111111111111', 'Soutelo de Aguiar',
     ST_SetSRID(ST_MakePoint(-7.70, 41.575), 4326), 20);

UPDATE vehicle v
SET hub_id= h.id, version= v.version + 1
FROM (VALUES
    ('EB-010', 'HUB-03'), ('EB-014', 'HUB-03'),
    ('EB-018', 'HUB-04'), ('EB-022', 'HUB-04'),
    ('EB-026', 'HUB-05'), ('EB-030', 'HUB-05')
) AS placed (vehicle_code, hub_code)
JOIN hub h ON h.code = placed.hub_code
WHERE v.code = placed.vehicle_code
  AND v.hub_id = '33333333-3333-3333-3333-333333333301';
