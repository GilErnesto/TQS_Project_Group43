-- Demo paths and points of interest around Vila Pouca de Aguiar, between HUB-01 and HUB-02. The places are real, but
-- their positions, the lines and the slopes are approximate: they are for the demo, not for finding the way.
INSERT INTO path_segment (id, geom, length_m, slope_pct, approved)
SELECT gen_random_uuid(), line, ST_Length(line::geography), slope_pct, approved
FROM (
    SELECT ST_GeomFromText(wkt, 4326) AS line, slope_pct, approved
    FROM (VALUES
        -- Ecopista do Corgo, from Vila Pouca de Aguiar (HUB-01) north to Pedras Salgadas (HUB-02)
        ('LINESTRING(-7.6447 41.5006, -7.6380 41.5085, -7.6290 41.5150)', 0.5, true),
        ('LINESTRING(-7.6290 41.5150, -7.6215 41.5225, -7.6160 41.5290)', 0.5, true),
        ('LINESTRING(-7.6160 41.5290, -7.6090 41.5360, -7.6030 41.5420)', -0.5, true),
        -- and south to Parada de Aguiar
        ('LINESTRING(-7.6447 41.5006, -7.6465 41.4880, -7.6480 41.4750)', -1.0, true),
        -- Up to the castle and back down to Vila Pouca de Aguiar
        ('LINESTRING(-7.6480 41.4750, -7.6590 41.4745, -7.6690 41.4760)', 5.0, true),
        ('LINESTRING(-7.6690 41.4760, -7.6560 41.4880, -7.6447 41.5006)', -1.8, true),
        -- Detour from the Ecopista to the viewpoint on the Padrela hillside
        ('LINESTRING(-7.6290 41.5150, -7.6180 41.5160, -7.6080 41.5180)', 6.0, true),
        ('LINESTRING(-7.6080 41.5180, -7.6125 41.5235, -7.6160 41.5290)', -7.0, true),
        -- A footpath straight up to the viewpoint, not approved for e-bikes and e-scooters
        ('LINESTRING(-7.6447 41.5006, -7.6080 41.5180)', 9.0, false)
    ) AS demo (wkt, slope_pct, approved)
) AS path;

INSERT INTO point_of_interest (id, name, kind, location)
SELECT gen_random_uuid(), name, kind, ST_SetSRID(ST_MakePoint(lon, lat), 4326)
FROM (VALUES
    ('Aldeia de Nuzedo', 'POI', 41.5150, -7.6293),
    ('Parque de Pedras Salgadas', 'POI', 41.5416, -7.6034),
    ('Parada de Aguiar', 'POI', 41.4752, -7.6482),
    ('Castelo de Aguiar da Pena', 'POI', 41.4760, -7.6692),
    ('Miradouro da encosta da Padrela', 'VIEWPOINT', 41.5180, -7.6078)
) AS demo (name, kind, lat, lon);
