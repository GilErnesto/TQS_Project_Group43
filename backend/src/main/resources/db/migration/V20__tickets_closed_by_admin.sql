-- A ticket closed by an admin returning or retiring the vehicle was not solved by the maintenance team: closed in time,
-- it does not count for the client's ticket SLA.
ALTER TABLE maintenance_ticket ADD COLUMN closed_by_admin boolean NOT NULL DEFAULT false;
