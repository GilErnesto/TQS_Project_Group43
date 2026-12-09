INSERT INTO hub (id, code, client_id, name, location, capacity) VALUES
    ('33333333-3333-3333-3333-333333333302', 'HUB-02', '11111111-1111-1111-1111-111111111111', 'Pedras Salgadas',
     ST_SetSRID(ST_MakePoint(-7.603, 41.542), 4326), 30);

UPDATE vehicle
SET hub_id= '33333333-3333-3333-3333-333333333302', version= version + 1
WHERE code IN (SELECT 'EB-' || lpad(n::text, 3, '0') FROM generate_series(4, 48, 4) AS n)
  AND hub_id = '33333333-3333-3333-3333-333333333301';

INSERT INTO account (id, name, email, password_hash, role, status, client_id, terms_accepted_at) VALUES
    ('55555555-5555-5555-5555-555555555501', 'Utilizador Demo', 'utilizador@demo.penedomove.pt',
     '$2y$10$UZoHYIzIDfusbnLCT/iNgOMmRgCoWLs0L4d5ys8baN1oQv/BBJeSe', 'USER', 'ACTIVE', NULL, now()),
    ('55555555-5555-5555-5555-555555555502', 'Gestor Demo', 'gestor@demo.penedomove.pt',
     '$2y$10$UZoHYIzIDfusbnLCT/iNgOMmRgCoWLs0L4d5ys8baN1oQv/BBJeSe', 'CLIENT_MANAGER', 'ACTIVE',
     '11111111-1111-1111-1111-111111111111', NULL),
    ('55555555-5555-5555-5555-555555555503', 'Técnico Demo', 'tecnico@demo.penedomove.pt',
     '$2y$10$UZoHYIzIDfusbnLCT/iNgOMmRgCoWLs0L4d5ys8baN1oQv/BBJeSe', 'TECHNICIAN', 'ACTIVE', NULL, NULL)
ON CONFLICT (email) DO NOTHING;
