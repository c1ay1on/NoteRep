"""Small in-memory sliding-window limiter. Assumes a single server process."""
import threading
import time


class RateLimiter:
    MAX_KEYS = 10_000

    def __init__(self, clock=time.monotonic):
        self._clock = clock
        self._lock = threading.Lock()
        self._hits: dict[str, tuple[float, list[float]]] = {}  # key -> (window, times)

    def _recent(self, key: str, window: float) -> list[float]:
        cutoff = self._clock() - window
        return [t for t in self._hits.get(key, (window, []))[1] if t > cutoff]

    def _prune(self) -> None:
        now = self._clock()
        self._hits = {k: (w, t) for k, (w, t) in self._hits.items() if t and t[-1] > now - w}

    def refund(self, key: str) -> None:
        """Take back the latest hit, for attempts that turn out to be fine."""
        with self._lock:
            if key in self._hits and self._hits[key][1]:
                self._hits[key][1].pop()

    def allow(self, key: str, limit: int, window: float = 60.0) -> bool:
        """Count one hit and say whether it is within the limit."""
        with self._lock:
            recent = self._recent(key, window)
            if len(recent) >= limit:
                return False
            if len(self._hits) >= self.MAX_KEYS:
                self._prune()
            self._hits[key] = (window, recent + [self._clock()])
            return True
