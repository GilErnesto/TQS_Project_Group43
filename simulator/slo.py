import math
from datetime import datetime, timezone

INSIDE_ZONE= (41.5006, -7.6447)
OUTSIDE_ZONE= (41.70, -7.30)
READY_BATTERY= 90


def percentile(values, pct):
    if not values:
        raise ValueError("no values")
    ordered= sorted(values)
    rank= max(1, math.ceil(pct / 100 * len(ordered)))
    return ordered[rank - 1]


def ready_for_trip(row, vehicle, hub):
    return (row["code"] == vehicle and row["state"] == "AVAILABLE" and row["hubCode"] == hub
            and row["lastReadingAt"] is not None)


def within_limit(latencies, limit_seconds, pct=95):
    measured= percentile(latencies, pct)
    return measured < limit_seconds, measured


def reading(vehicle_id, now, position, hub_id=None):
    lat, lon= position
    return {
        "vehicleId": vehicle_id,
        "timestamp": now.astimezone(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z"),
        "batteryPercent": READY_BATTERY,
        "position": {"lat": lat, "lon": lon},
        "hubId": hub_id,
        "locked": hub_id is not None,
        "fault": None,
    }


def alert_latency(alert):
    return (_instant(alert["raisedAt"]) - _instant(alert["readingAt"])).total_seconds()


def _instant(text):
    return datetime.fromisoformat(text.replace("Z", "+00:00"))
