CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE client (
    id uuid PRIMARY KEY,
    name text NOT NULL,
    type text NOT NULL CHECK (type IN ('MUNICIPALITY', 'PARISH_COUNCIL', 'TOURISM_COMPANY')),
    commission_pct numeric(5, 2) NOT NULL DEFAULT 0 CHECK (commission_pct BETWEEN 0 AND 100),
    sla_availability_target_pct numeric(5, 2) CHECK (sla_availability_target_pct BETWEEN 0 AND 100),
    sla_ticket_target_pct numeric(5, 2) CHECK (sla_ticket_target_pct BETWEEN 0 AND 100),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE hub (
    id uuid PRIMARY KEY,
    code text NOT NULL UNIQUE,
    client_id uuid NOT NULL REFERENCES client (id),
    name text NOT NULL,
    location geometry(Point, 4326) NOT NULL,
    capacity integer NOT NULL CHECK (capacity > 0),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX hub_client_idx ON hub (client_id);
CREATE INDEX hub_location_idx ON hub USING gist (location);

CREATE TABLE restricted_zone (
    id uuid PRIMARY KEY,
    client_id uuid NOT NULL REFERENCES client (id),
    name text NOT NULL,
    area geometry(MultiPolygon, 4326) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX restricted_zone_client_idx ON restricted_zone (client_id);
CREATE INDEX restricted_zone_area_idx ON restricted_zone USING gist (area);

CREATE TABLE account (
    id uuid PRIMARY KEY,
    name text NOT NULL,
    email text NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash text,
    role text NOT NULL CHECK (role IN ('USER', 'CLIENT_MANAGER', 'TECHNICIAN', 'ADMIN')),
    status text NOT NULL CHECK (status IN ('ACTIVE', 'PENDING_PASSWORD', 'DEACTIVATED')),
    client_id uuid REFERENCES client (id),
    terms_accepted_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (role <> 'CLIENT_MANAGER' OR client_id IS NOT NULL),
    CHECK (status <> 'ACTIVE' OR password_hash IS NOT NULL)
);
CREATE INDEX account_client_idx ON account (client_id);

CREATE TABLE resident_request (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    client_id uuid NOT NULL REFERENCES client (id),
    status text NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_at timestamptz NOT NULL,
    decided_at timestamptz,
    decided_by uuid REFERENCES account (id)
);
CREATE INDEX resident_request_client_idx ON resident_request (client_id);
CREATE UNIQUE INDEX resident_request_open_idx ON resident_request (account_id, client_id)
    WHERE status IN ('PENDING', 'APPROVED');

CREATE TABLE role_change (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    from_role text NOT NULL,
    to_role text NOT NULL,
    author_id uuid NOT NULL REFERENCES account (id),
    changed_at timestamptz NOT NULL
);

CREATE TABLE password_setup_token (
    token_hash text PRIMARY KEY CHECK (length(token_hash) = 64),
    account_id uuid NOT NULL REFERENCES account (id),
    expires_at timestamptz NOT NULL,
    used boolean NOT NULL DEFAULT false
);

CREATE TABLE rule_set (
    id uuid PRIMARY KEY,
    client_id uuid NOT NULL REFERENCES client (id),
    max_duration_min integer NOT NULL DEFAULT 120 CHECK (max_duration_min > 0),
    overtime_rate_per_min numeric(8, 2) NOT NULL CHECK (overtime_rate_per_min >= 0),
    no_show_fee numeric(10, 2) NOT NULL DEFAULT 4 CHECK (no_show_fee >= 0),
    valid_from timestamptz NOT NULL,
    valid_to timestamptz,
    created_by uuid REFERENCES account (id),
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (valid_to IS NULL OR valid_to > valid_from)
);
CREATE UNIQUE INDEX rule_set_current_idx ON rule_set (client_id) WHERE valid_to IS NULL;

CREATE TABLE tariff (
    rule_set_id uuid NOT NULL REFERENCES rule_set (id),
    vehicle_type text NOT NULL CHECK (vehicle_type IN ('E_BIKE', 'E_SCOOTER')),
    user_profile text NOT NULL CHECK (user_profile IN ('TOURIST', 'RESIDENT')),
    price_per_min numeric(8, 2) NOT NULL CHECK (price_per_min >= 0),
    PRIMARY KEY (rule_set_id, vehicle_type, user_profile)
);

CREATE TABLE vehicle_permission (
    rule_set_id uuid NOT NULL REFERENCES rule_set (id),
    vehicle_type text NOT NULL CHECK (vehicle_type IN ('E_BIKE', 'E_SCOOTER')),
    user_profile text NOT NULL CHECK (user_profile IN ('TOURIST', 'RESIDENT')),
    PRIMARY KEY (rule_set_id, vehicle_type, user_profile)
);

CREATE TABLE vehicle (
    id uuid PRIMARY KEY,
    code text NOT NULL UNIQUE,
    client_id uuid NOT NULL REFERENCES client (id),
    hub_id uuid REFERENCES hub (id),
    type text NOT NULL CHECK (type IN ('E_BIKE', 'E_SCOOTER')),
    model text,
    state text NOT NULL
        CHECK (state IN ('AVAILABLE', 'RESERVED', 'IN_USE', 'UNAVAILABLE', 'MAINTENANCE', 'RETIRED')),
    battery_percent integer NOT NULL CHECK (battery_percent BETWEEN 0 AND 100),
    last_position geometry(Point, 4326),
    last_reading_at timestamptz,
    retired_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0
);
CREATE INDEX vehicle_client_idx ON vehicle (client_id);
CREATE INDEX vehicle_hub_idx ON vehicle (hub_id);

CREATE TABLE vehicle_state_change (
    id bigserial PRIMARY KEY,
    vehicle_id uuid NOT NULL REFERENCES vehicle (id),
    from_state text NOT NULL,
    to_state text NOT NULL,
    hub_id uuid REFERENCES hub (id),
    cause text NOT NULL CHECK (cause IN ('TELEMETRY', 'BOOKING', 'TRIP', 'TICKET', 'MANUAL')),
    changed_at timestamptz NOT NULL
);
CREATE INDEX vehicle_state_change_vehicle_idx ON vehicle_state_change (vehicle_id, changed_at);
CREATE INDEX vehicle_state_change_hub_idx ON vehicle_state_change (hub_id, changed_at);

CREATE TABLE recurring_booking (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    hub_id uuid NOT NULL REFERENCES hub (id),
    vehicle_type text CHECK (vehicle_type IN ('E_BIKE', 'E_SCOOTER')),
    weekdays integer NOT NULL CHECK (weekdays BETWEEN 1 AND 127),
    local_time time NOT NULL,
    time_zone text NOT NULL DEFAULT 'Europe/Lisbon',
    status text NOT NULL CHECK (status IN ('ACTIVE', 'PAUSED', 'DELETED')),
    consent_given_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE booking (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    vehicle_id uuid NOT NULL REFERENCES vehicle (id),
    hub_id uuid NOT NULL REFERENCES hub (id),
    recurring_booking_id uuid REFERENCES recurring_booking (id),
    rule_set_id uuid NOT NULL REFERENCES rule_set (id),
    user_profile text NOT NULL CHECK (user_profile IN ('TOURIST', 'RESIDENT')),
    status text NOT NULL CHECK (status IN ('ACTIVE', 'STARTED', 'EXPIRED', 'CANCELLED')),
    start_at timestamptz NOT NULL,
    hold_until timestamptz NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    cancelled_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    CHECK (hold_until > start_at)
);
CREATE UNIQUE INDEX booking_active_vehicle_idx ON booking (vehicle_id) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX booking_active_account_idx ON booking (account_id) WHERE status = 'ACTIVE';

CREATE TABLE trip (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    vehicle_id uuid NOT NULL REFERENCES vehicle (id),
    booking_id uuid UNIQUE REFERENCES booking (id),
    rule_set_id uuid NOT NULL REFERENCES rule_set (id),
    user_profile text NOT NULL CHECK (user_profile IN ('TOURIST', 'RESIDENT')),
    start_hub_id uuid NOT NULL REFERENCES hub (id),
    end_hub_id uuid REFERENCES hub (id),
    status text NOT NULL CHECK (status IN ('ACTIVE', 'ENDED')),
    started_at timestamptz NOT NULL,
    ended_at timestamptz,
    billed_minutes integer CHECK (billed_minutes >= 0),
    overtime_minutes integer CHECK (overtime_minutes >= 0),
    normal_amount numeric(10, 2),
    overtime_amount numeric(10, 2),
    final_amount numeric(10, 2),
    version bigint NOT NULL DEFAULT 0,
    CHECK (status = 'ACTIVE' OR (ended_at IS NOT NULL AND end_hub_id IS NOT NULL))
);
CREATE UNIQUE INDEX trip_active_vehicle_idx ON trip (vehicle_id) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX trip_active_account_idx ON trip (account_id) WHERE status = 'ACTIVE';
CREATE INDEX trip_account_idx ON trip (account_id, started_at);

CREATE TABLE telemetry_reading (
    id bigserial PRIMARY KEY,
    vehicle_id uuid NOT NULL REFERENCES vehicle (id),
    read_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL,
    battery_percent integer NOT NULL CHECK (battery_percent BETWEEN 0 AND 100),
    position geometry(Point, 4326) NOT NULL,
    locked boolean NOT NULL,
    fault_code text,
    trip_id uuid REFERENCES trip (id)
);
CREATE INDEX telemetry_reading_vehicle_idx ON telemetry_reading (vehicle_id, read_at);
CREATE INDEX telemetry_reading_read_at_idx ON telemetry_reading (read_at);

CREATE TABLE maintenance_ticket (
    id uuid PRIMARY KEY,
    vehicle_id uuid NOT NULL REFERENCES vehicle (id),
    hub_id uuid REFERENCES hub (id),
    fault_code text NOT NULL,
    severity text NOT NULL CHECK (severity IN ('BLOCKING', 'MINOR')),
    status text NOT NULL CHECK (status IN ('OPEN', 'ASSIGNED', 'CLOSED')),
    opened_by uuid REFERENCES account (id),
    opened_at timestamptz NOT NULL,
    sla_deadline timestamptz NOT NULL,
    assignee_id uuid REFERENCES account (id),
    closed_at timestamptz,
    repair_notes text,
    damage_cause text,
    closed_within_sla boolean,
    billing text CHECK (billing IN ('FREE', 'CHARGED')),
    charged_trip_id uuid REFERENCES trip (id),
    version bigint NOT NULL DEFAULT 0,
    CHECK (status <> 'ASSIGNED' OR assignee_id IS NOT NULL),
    CHECK (status <> 'CLOSED' OR (closed_at IS NOT NULL AND billing IS NOT NULL)),
    CHECK (billing IS DISTINCT FROM 'CHARGED' OR charged_trip_id IS NOT NULL)
);
CREATE INDEX maintenance_ticket_status_idx ON maintenance_ticket (status, sla_deadline);

CREATE TABLE ticket_assignment (
    id uuid PRIMARY KEY,
    ticket_id uuid NOT NULL REFERENCES maintenance_ticket (id),
    from_technician_id uuid REFERENCES account (id),
    to_technician_id uuid NOT NULL REFERENCES account (id),
    changed_by uuid NOT NULL REFERENCES account (id),
    changed_at timestamptz NOT NULL
);

CREATE TABLE fault_alert (
    id uuid PRIMARY KEY,
    vehicle_id uuid NOT NULL REFERENCES vehicle (id),
    hub_id uuid REFERENCES hub (id),
    fault_code text NOT NULL,
    reading_at timestamptz NOT NULL,
    status text NOT NULL CHECK (status IN ('OPEN', 'TICKETED')),
    ticket_id uuid REFERENCES maintenance_ticket (id),
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (status <> 'TICKETED' OR ticket_id IS NOT NULL)
);
CREATE INDEX fault_alert_status_idx ON fault_alert (status, reading_at);

CREATE TABLE zone_exit_alert (
    id uuid PRIMARY KEY,
    trip_id uuid NOT NULL REFERENCES trip (id),
    vehicle_id uuid NOT NULL REFERENCES vehicle (id),
    account_id uuid NOT NULL REFERENCES account (id),
    zone_id uuid NOT NULL REFERENCES restricted_zone (id),
    position geometry(Point, 4326) NOT NULL,
    reading_at timestamptz NOT NULL,
    raised_at timestamptz NOT NULL,
    status text NOT NULL CHECK (status IN ('OPEN', 'CLOSED')),
    closed_at timestamptz,
    closed_by uuid REFERENCES account (id),
    close_reason text CHECK (close_reason IN ('RETURNED', 'ADMIN'))
);

CREATE TABLE payment_method (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    type text NOT NULL CHECK (type IN ('MB_WAY', 'CARD', 'WALLET', 'PAYPAL')),
    gateway_reference text NOT NULL,
    label text,
    created_at timestamptz NOT NULL DEFAULT now(),
    removed_at timestamptz
);

CREATE TABLE charge (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    kind text NOT NULL CHECK (kind IN ('TRIP', 'NO_SHOW', 'DAMAGE')),
    trip_id uuid REFERENCES trip (id),
    booking_id uuid REFERENCES booking (id),
    ticket_id uuid REFERENCES maintenance_ticket (id),
    amount numeric(10, 2) NOT NULL CHECK (amount >= 0),
    status text NOT NULL CHECK (status IN ('PENDING', 'PAID', 'UNPAID', 'REFUNDED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    due_at timestamptz NOT NULL,
    paid_at timestamptz,
    CHECK (kind <> 'TRIP' OR trip_id IS NOT NULL),
    CHECK (kind <> 'NO_SHOW' OR booking_id IS NOT NULL),
    CHECK (kind <> 'DAMAGE' OR ticket_id IS NOT NULL)
);
CREATE INDEX charge_account_status_idx ON charge (account_id, status);

CREATE TABLE payment_attempt (
    id uuid PRIMARY KEY,
    charge_id uuid NOT NULL REFERENCES charge (id),
    payment_method_id uuid NOT NULL REFERENCES payment_method (id),
    gateway_reference text,
    status text NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'REFUSED', 'EXPIRED')),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE revenue_share (
    charge_id uuid PRIMARY KEY REFERENCES charge (id),
    client_id uuid NOT NULL REFERENCES client (id),
    gross numeric(10, 2) NOT NULL,
    commission_pct numeric(5, 2) NOT NULL,
    commission_amount numeric(10, 2) NOT NULL,
    client_net numeric(10, 2) NOT NULL,
    recorded_at timestamptz NOT NULL,
    reversed_at timestamptz,
    CHECK (commission_amount + client_net = gross)
);

CREATE TABLE notification (
    id uuid PRIMARY KEY,
    account_id uuid NOT NULL REFERENCES account (id),
    type text NOT NULL,
    message text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    read_at timestamptz
);
CREATE INDEX notification_account_idx ON notification (account_id, created_at);

CREATE TABLE point_of_interest (
    id uuid PRIMARY KEY,
    name text NOT NULL,
    kind text NOT NULL CHECK (kind IN ('VIEWPOINT', 'POI')),
    location geometry(Point, 4326) NOT NULL
);
CREATE INDEX point_of_interest_location_idx ON point_of_interest USING gist (location);

CREATE TABLE path_segment (
    id uuid PRIMARY KEY,
    geom geometry(LineString, 4326) NOT NULL,
    length_m numeric(10, 2) NOT NULL CHECK (length_m > 0),
    slope_pct numeric(5, 2) NOT NULL,
    approved boolean NOT NULL DEFAULT false
);
CREATE INDEX path_segment_geom_idx ON path_segment USING gist (geom);
