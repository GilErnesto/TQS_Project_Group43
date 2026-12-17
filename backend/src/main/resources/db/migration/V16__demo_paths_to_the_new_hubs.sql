-- Demo paths from HUB-03, HUB-04 and HUB-05 to the network of V13. The lines and the slopes are approximate: they are
-- for the demo, not for finding the way. Each one starts exactly at its hub and ends at a point that already joins the network.
INSERT INTO path_segment (id, geom, length_m, slope_pct, approved)
SELECT gen_random_uuid(), line, ST_Length(line::geography), slope_pct, approved
FROM (
    SELECT ST_GeomFromText(wkt, 4326) AS line, slope_pct, approved
    FROM (VALUES
        -- Bornes de Aguiar (HUB-03) east to the castle
        ('LINESTRING(-7.6900 41.4750, -7.6800 41.4755, -7.6690 41.4760)', 3.0, true),
        -- Sabroso de Aguiar (HUB-04) west to Parada de Aguiar
        ('LINESTRING(-7.5400 41.4500, -7.5800 41.4640, -7.6160 41.4700, -7.6480 41.4750)', -1.5, true),
        -- Soutelo de Aguiar (HUB-05) south-east to Pedras Salgadas (HUB-02)
        ('LINESTRING(-7.7000 41.5750, -7.6600 41.5650, -7.6200 41.5520, -7.6030 41.5420)', -0.8, true)
    ) AS demo (wkt, slope_pct, approved)
) AS path;
