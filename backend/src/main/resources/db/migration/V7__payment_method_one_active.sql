-- US4.1: a user has at most one active payment method; replacing it sets removed_at on the old one first.
CREATE UNIQUE INDEX payment_method_one_active_idx ON payment_method (account_id) WHERE removed_at IS NULL;
