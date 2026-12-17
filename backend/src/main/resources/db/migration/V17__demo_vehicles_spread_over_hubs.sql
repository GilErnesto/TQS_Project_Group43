-- The 50 demo vehicles are spread evenly over the five demo hubs: EB-001 to HUB-01, EB-002 to HUB-02, and so on,
-- starting again at HUB-01 for EB-006. A vehicle that is out on a trip (no hub) is left alone.
UPDATE vehicle v
SET hub_id= h.id, version= v.version + 1
FROM (
    SELECT numbered.id, 'HUB-0' || ((numbered.n - 1) % 5 + 1) AS hub_code
    FROM (
        SELECT id, CAST(substring(code FROM 4) AS integer) AS n
        FROM vehicle
        WHERE code ~ '^EB-0[0-4][0-9]$' OR code = 'EB-050'
    ) AS numbered
) AS placed
JOIN hub h ON h.code = placed.hub_code
WHERE v.id = placed.id
  AND v.hub_id IS NOT NULL
  AND v.hub_id <> h.id;
