ALTER TABLE client ADD COLUMN removed_at timestamptz;

CREATE UNIQUE INDEX client_name_active_idx ON client (lower(name)) WHERE removed_at IS NULL;

CREATE TABLE client_change (
    id uuid PRIMARY KEY,
    client_id uuid NOT NULL REFERENCES client (id),
    action text NOT NULL CHECK (action IN ('CREATED', 'UPDATED', 'REMOVED')),
    before_terms jsonb,
    after_terms jsonb,
    changed_by uuid NOT NULL REFERENCES account (id),
    changed_at timestamptz NOT NULL,
    CHECK (action <> 'CREATED' OR (before_terms IS NULL AND after_terms IS NOT NULL)),
    CHECK (action <> 'UPDATED' OR (before_terms IS NOT NULL AND after_terms IS NOT NULL)),
    CHECK (action <> 'REMOVED' OR (before_terms IS NOT NULL AND after_terms IS NULL))
);
CREATE INDEX client_change_client_idx ON client_change (client_id, changed_at);
