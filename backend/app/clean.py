"""Reject values that the database or a JSON reply cannot hold."""
import math

MAX_DEPTH = 20


def is_clean(value, depth: int = 0) -> bool:
    """False for NUL bytes, lone surrogates, NaN, infinity or very deep nesting."""
    if depth > MAX_DEPTH:
        return False
    if isinstance(value, str):
        try:
            value.encode()
        except UnicodeEncodeError:
            return False
        return "\x00" not in value
    if isinstance(value, float):
        return math.isfinite(value)
    if isinstance(value, dict):
        return all(is_clean(k, depth + 1) and is_clean(v, depth + 1) for k, v in value.items())
    if isinstance(value, list):
        return all(is_clean(item, depth + 1) for item in value)
    return True
