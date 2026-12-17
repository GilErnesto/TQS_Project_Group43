UPDATE telemetry_reading SET trip_id = NULL WHERE trip_id IN (SELECT id FROM trip WHERE status <> 'ACTIVE');
