ALTER TABLE restricted_zone ADD COLUMN removed_at timestamptz;

ALTER TABLE zone_exit_alert ADD COLUMN ended_at timestamptz;
CREATE INDEX zone_exit_alert_trip_idx ON zone_exit_alert (trip_id, raised_at);
CREATE INDEX zone_exit_alert_status_idx ON zone_exit_alert (status, raised_at);

INSERT INTO restricted_zone (id, client_id, name, area) VALUES (
    '55555555-5555-5555-5555-555555555501',
    '11111111-1111-1111-1111-111111111111',
    'Vila Pouca de Aguiar',
    ST_Multi(ST_MakeEnvelope(-7.78, 41.40, -7.50, 41.60, 4326)));

CREATE FUNCTION valid_area(geojson text) RETURNS boolean LANGUAGE plpgsql IMMUTABLE AS $$
DECLARE
    shape geometry;
BEGIN
    shape := ST_GeomFromGeoJSON(geojson);
    RETURN GeometryType(shape) IN ('POLYGON', 'MULTIPOLYGON') AND ST_IsValid(shape);
EXCEPTION WHEN OTHERS THEN
    RETURN false;
END
$$;
