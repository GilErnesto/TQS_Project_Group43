-- US4.4: from now on the commission is recorded when a charge is paid; this records the ones paid before
INSERT INTO revenue_share (charge_id, client_id, gross, commission_pct, commission_amount, client_net, recorded_at)
SELECT ch.id, c.id, ch.amount, c.commission_pct,
       round(ch.amount * c.commission_pct / 100, 2),
       ch.amount - round(ch.amount * c.commission_pct / 100, 2),
       coalesce(ch.paid_at, ch.created_at)
FROM charge ch
LEFT JOIN trip t ON t.id = ch.trip_id
LEFT JOIN booking b ON b.id = ch.booking_id
JOIN vehicle v ON v.id = coalesce(t.vehicle_id, b.vehicle_id)
JOIN client c ON c.id = v.client_id
WHERE ch.status = 'PAID' AND ch.kind IN ('TRIP', 'NO_SHOW')
ON CONFLICT (charge_id) DO NOTHING;
