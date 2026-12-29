"""CONTRACT.md core-model types used by the API.

Accepts snake_case (the API convention) or the Kotlin property names (camelCase).
"""
from enum import Enum
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field
from pydantic.alias_generators import to_camel


class EditType(str, Enum):
    REVERSAL = "REVERSAL"
    PHONETIC = "PHONETIC"
    JOINED_SPLIT_WORD = "JOINED_SPLIT_WORD"
    SPLIT_MERGED_WORDS = "SPLIT_MERGED_WORDS"
    MISSING_LETTER = "MISSING_LETTER"
    EXTRA_LETTER = "EXTRA_LETTER"
    LETTER_ORDER = "LETTER_ORDER"
    MISSING_WORD = "MISSING_WORD"
    CASE_FIX = "CASE_FIX"
    OTHER = "OTHER"


class CoreModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)


class Box(CoreModel):
    left: float
    top: float
    right: float
    bottom: float


class RecognizedWord(CoreModel):
    text: str
    stroke_indices: list[int]
    box: Box
    line_index: int


class RecognizedLine(CoreModel):
    line_index: int
    candidates: list[str]
    words: list[RecognizedWord] = Field(default_factory=list)


class EngineInput(CoreModel):
    lines: list[RecognizedLine]
    language: str = "en"
    child_age: int | None = None


class Token(CoreModel):
    text: str
    original: str | None = None
    alternatives: list[str] = Field(default_factory=list)
    confidence: float = Field(ge=0, le=1)
    edit_types: list[EditType] = Field(default_factory=list)
    accepted: bool | None = None


class Correction(CoreModel):
    original_text: str
    tokens: list[Token]
    corrected_text: str
    source: Literal["rules", "rules+llm"]
