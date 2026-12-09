from dataclasses import dataclass


@dataclass(frozen=True)
class Config:
    mqtt_host: str
    mqtt_port: int
    vehicle_count: int
    interval_seconds: float
    seed: int
    scenario: str
    fault_rate: float

    @classmethod
    def from_env(cls, env):
        return cls(
            mqtt_host=env.get("MQTT_HOST", "localhost"),
            mqtt_port=int(env.get("MQTT_PORT", "1883")),
            vehicle_count=int(env.get("VEHICLE_COUNT", "10")),
            interval_seconds=float(env.get("INTERVAL_SECONDS", "5")),
            seed=int(env.get("SEED", "1")),
            scenario=env.get("SCENARIO", "normal"),
            fault_rate=float(env.get("FAULT_RATE", "0.0003")),
        )
