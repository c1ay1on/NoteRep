"""Settings, read from environment variables."""
import ipaddress
import os
import secrets
from dataclasses import dataclass, field
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit

MB = 1024 * 1024


def _is_external_host(host: str) -> bool:
    """True for public hosts. Render's internal hostnames have no dot."""
    if not host or host == "localhost" or "." not in host and ":" not in host:
        return False
    try:
        address = ipaddress.ip_address(host)
    except ValueError:
        return True
    return not (address.is_private or address.is_loopback)


def normalize_database_url(url: str) -> str:
    """Accept postgres:// and postgresql://, use psycopg 3, require SSL externally."""
    for prefix in ("postgres://", "postgresql://"):
        if url.startswith(prefix):
            url = "postgresql+psycopg://" + url[len(prefix):]
            break
    if not url.startswith("postgresql"):
        return url
    parts = urlsplit(url)
    query = dict(parse_qsl(parts.query))
    if "sslmode" not in query and _is_external_host(parts.hostname or ""):
        query["sslmode"] = "require"
    return urlunsplit(parts._replace(query=urlencode(query)))


@dataclass
class Settings:
    database_url: str = "sqlite:///./noterep.db"
    secret_key: str = field(default_factory=lambda: secrets.token_urlsafe(32))
    cookie_secure: bool = False
    groq_api_key: str | None = None
    groq_model: str = "openai/gpt-oss-20b"
    groq_timeout: float = 8.0
    max_pdf_bytes: int = 10 * MB
    # Requests per minute. A whole class may share one school IP address.
    join_limit_per_ip: int = 40
    join_limit_total: int = 300
    refine_limit_per_child: int = 30

    @classmethod
    def from_env(cls) -> "Settings":
        settings = cls(
            database_url=os.getenv("DATABASE_URL") or cls.database_url,
            cookie_secure=bool(os.getenv("RENDER") or os.getenv("COOKIE_SECURE")),
            groq_api_key=os.getenv("GROQ_API_KEY") or None,
            groq_model=os.getenv("GROQ_MODEL") or cls.groq_model,
        )
        if os.getenv("SECRET_KEY"):
            settings.secret_key = os.environ["SECRET_KEY"]
        return settings
