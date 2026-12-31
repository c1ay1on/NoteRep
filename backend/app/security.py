"""Tokens, join codes and PIN hashing."""
import secrets

import bcrypt
from sqlalchemy import select
from sqlalchemy.orm import InstrumentedAttribute, Session

# No 0/O or 1/I: codes are read aloud and typed by children.
CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
CODE_LENGTH = 6


def new_token() -> str:
    return secrets.token_urlsafe(32)


def new_code() -> str:
    return "".join(secrets.choice(CODE_ALPHABET) for _ in range(CODE_LENGTH))


def unique_code(db: Session, column: InstrumentedAttribute) -> str:
    for _ in range(20):
        code = new_code()
        if db.scalar(select(column).where(column == code)) is None:
            return code
    raise RuntimeError("could not generate a unique code")


def normalize_code(code: str) -> str:
    """Upper-case and drop spaces, hyphens and anything else a code can't contain."""
    return "".join(c for c in code.upper() if c.isascii() and c.isalnum())


def hash_pin(pin: str) -> str:
    return bcrypt.hashpw(pin.encode(), bcrypt.gensalt()).decode()


def verify_pin(pin: str, pin_hash: str) -> bool:
    try:
        return bcrypt.checkpw(pin.encode(), pin_hash.encode())
    except ValueError:
        return False
