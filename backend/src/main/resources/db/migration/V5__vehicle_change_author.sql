ALTER TABLE vehicle_state_change ADD COLUMN changed_by uuid REFERENCES account (id);
