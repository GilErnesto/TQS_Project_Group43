from datetime import datetime, timezone

from fleet import Fleet
from main import run


class FakePublisher:
    def __init__(self):
        self.batches= []

    def publish_all(self, readings):
        self.batches.append(readings)


def test_publishes_one_batch_per_tick_and_sleeps_between_them():
    publisher= FakePublisher()
    sleeps= []

    run(
        Fleet(count=3, seed=1, scenario="normal"),
        publisher,
        interval_seconds=5.0,
        sleep=sleeps.append,
        now=lambda: datetime(2026, 11, 22, 18, 0, 0, tzinfo=timezone.utc),
        max_ticks=4,
    )

    assert len(publisher.batches) == 4
    assert all(len(batch) == 3 for batch in publisher.batches)
    assert sleeps == [5.0] * 4


def test_each_batch_uses_the_current_time():
    publisher= FakePublisher()
    clock= iter(
        datetime(2026, 11, 22, 18, 0, second, tzinfo=timezone.utc) for second in (0, 5)
    )

    run(
        Fleet(count=1, seed=1, scenario="normal"),
        publisher,
        interval_seconds=5.0,
        sleep=lambda _: None,
        now=lambda: next(clock),
        max_ticks=2,
    )

    assert [b[0]["timestamp"] for b in publisher.batches] == [
        "2026-11-22T18:00:00Z",
        "2026-11-22T18:00:05Z",
    ]
