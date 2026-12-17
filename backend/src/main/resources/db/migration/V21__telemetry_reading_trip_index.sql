-- The end of a trip unlinks its readings; without this index it reads the whole table. Few readings have a trip.
CREATE INDEX telemetry_reading_trip_idx ON telemetry_reading (trip_id) WHERE trip_id IS NOT NULL;
