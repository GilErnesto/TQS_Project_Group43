UPDATE account SET client_id= NULL WHERE role <> 'CLIENT_MANAGER' AND client_id IS NOT NULL;
ALTER TABLE account ADD CONSTRAINT account_client_only_for_managers CHECK (role = 'CLIENT_MANAGER' OR client_id IS NULL);
