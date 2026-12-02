ALTER TABLE hub ADD COLUMN removed_at timestamptz;

CREATE TABLE hub_change (
    id uuid PRIMARY KEY,
    hub_id uuid NOT NULL REFERENCES hub (id),
    action text NOT NULL CHECK (action IN ('CREATED', 'UPDATED', 'REMOVED')),
    before_terms jsonb,
    after_terms jsonb,
    changed_by uuid NOT NULL REFERENCES account (id),
    changed_at timestamptz NOT NULL,
    CHECK (action <> 'CREATED' OR (before_terms IS NULL AND after_terms IS NOT NULL)),
    CHECK (action <> 'UPDATED' OR (before_terms IS NOT NULL AND after_terms IS NOT NULL)),
    CHECK (action <> 'REMOVED' OR (before_terms IS NOT NULL AND after_terms IS NULL))
);
CREATE INDEX hub_change_hub_idx ON hub_change (hub_id, changed_at);
