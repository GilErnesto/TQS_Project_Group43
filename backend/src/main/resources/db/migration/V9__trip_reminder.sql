-- US8.2: the reminder sent before a trip reaches its maximum duration is sent once.
ALTER TABLE trip ADD COLUMN reminded_at timestamptz;
