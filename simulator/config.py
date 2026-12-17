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
    api_url: str
    sim_password: str
    in_use_share: float
    fault_every_seconds: float
    zone_exit_every_seconds: float
    auto_close_seconds: float
    ride_speed_kmh: float
    report_share: float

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
            api_url=env.get("API_URL", "http://localhost:8080"),
            sim_password=env.get("SIM_PASSWORD", "penedomove-demo"),
            in_use_share=float(env.get("IN_USE_SHARE", "0.6")),
            fault_every_seconds=float(env.get("FAULT_EVERY_SECONDS", "300")),
            zone_exit_every_seconds=float(env.get("ZONE_EXIT_EVERY_SECONDS", "120")),
            auto_close_seconds=float(env.get("AUTO_CLOSE_SECONDS", "3600")),
            ride_speed_kmh=float(env.get("RIDE_SPEED_KMH", "25")),
            report_share=float(env.get("REPORT_SHARE", "0.5")),
        )
