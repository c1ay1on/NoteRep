"""PatternSummary and WorkMeta handling for uploaded works."""
import json
from datetime import datetime, timedelta, timezone
from typing import Annotated

from fastapi import HTTPException
from pydantic import AliasChoices, BaseModel, Field, ValidationError

from .clean import is_clean
from .models import utcnow
from .refine_schemas import EditType


Count = Annotated[int, Field(ge=0, le=1_000_000)]  # fits a Kotlin Int


class PatternSummary(BaseModel):
    counts: dict[EditType, Count] = Field(default_factory=dict)
    low_confidence_words: list[str] = Field(
        default_factory=list, validation_alias=AliasChoices("low_confidence_words", "lowConfidenceWords")
    )
    word_count: Count = Field(0, validation_alias=AliasChoices("word_count", "wordCount"))


def parse_object(name: str, text: str) -> dict:
    try:
        value = json.loads(text)
    except (ValueError, RecursionError):
        value = None
    if not isinstance(value, dict):
        raise HTTPException(422, f"{name} must be a JSON object")
    if not is_clean(value):
        raise HTTPException(422, f"{name} contains characters or numbers that cannot be stored")
    return value


def parse_summary(text: str) -> dict:
    try:
        summary = PatternSummary.model_validate(parse_object("summary", text))
    except ValidationError:
        raise HTTPException(422, "summary does not match PatternSummary") from None
    return summary.model_dump(mode="json")


def work_title(meta: dict) -> str:
    title = meta.get("title")
    return (title.strip()[:200] if isinstance(title, str) else "") or "Untitled work"


def written_at(meta: dict) -> datetime:
    """The app works offline, so prefer the date in meta over the upload time."""
    now = utcnow()
    value = meta.get("date_iso") or meta.get("dateIso")
    if not isinstance(value, str):
        return now
    try:
        parsed = datetime.fromisoformat(value)
        if parsed.tzinfo is None:
            parsed = parsed.replace(tzinfo=timezone.utc)
        if len(value) == 10:  # date only
            parsed = now if parsed.date() == now.date() else parsed.replace(hour=12)
        parsed = parsed.astimezone(timezone.utc)
    except (ValueError, OverflowError):
        return now
    return parsed if 2000 <= parsed.year and parsed <= now + timedelta(days=1) else now


def with_first_name(meta: dict, first_name: str) -> dict:
    """Never keep a surname the app may have put in meta."""
    return {k: (first_name if k in ("child_name", "childName") else v) for k, v in meta.items()}
