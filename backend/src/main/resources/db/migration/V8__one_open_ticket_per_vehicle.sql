-- US10.1: a vehicle has at most one open (OPEN or ASSIGNED) maintenance ticket at a time.
CREATE UNIQUE INDEX maintenance_ticket_open_vehicle_idx ON maintenance_ticket (vehicle_id)
    WHERE status IN ('OPEN', 'ASSIGNED');
