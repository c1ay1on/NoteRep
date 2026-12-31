"""Engine and session setup for SQLite or Postgres."""
from sqlalchemy import create_engine, event
from sqlalchemy.engine import Engine
from sqlalchemy.orm import DeclarativeBase

from .config import normalize_database_url


class Base(DeclarativeBase):
    pass


def make_engine(url: str) -> Engine:
    url = normalize_database_url(url)
    # hide_parameters keeps children's text and tokens out of error logs.
    if not url.startswith("sqlite"):
        return create_engine(url, pool_pre_ping=True, hide_parameters=True)

    engine = create_engine(url, connect_args={"check_same_thread": False}, hide_parameters=True)

    @event.listens_for(engine, "connect")
    def _enable_foreign_keys(connection, _record):
        connection.execute("PRAGMA foreign_keys=ON")

    return engine
