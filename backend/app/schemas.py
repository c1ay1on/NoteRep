"""Request bodies for the JSON API (snake_case, as in CONTRACT.md)."""
from typing import Annotated

from pydantic import AfterValidator, BaseModel, Field, StringConstraints, model_validator

from .clean import is_clean


def _storable(value):
    if not is_clean(value):
        raise ValueError("contains characters or numbers that cannot be stored")
    return value


def _first_word(value: str) -> str:
    words = value.split()
    if not words:
        raise ValueError("a first name is required")
    return words[0][:40]


class Body(BaseModel):
    _check = model_validator(mode="before")(_storable)


Name = Annotated[
    str,
    StringConstraints(strip_whitespace=True, min_length=1, max_length=80),
    AfterValidator(_storable),
]
Pin = Annotated[str, StringConstraints(pattern=r"^[0-9]{4,8}$")]
# Store first names only: anything after the first space is dropped.
FirstName = Annotated[Name, AfterValidator(_first_word)]


class TeacherCreate(Body):
    name: Name
    pin: Pin


class ClassCreate(Body):
    name: Name


class ChildJoin(Body):
    class_code: str | None = Field(None, max_length=20)
    first_name: FirstName
    age: int = Field(ge=4, le=17)


class ParentJoin(Body):
    family_code: str = Field(min_length=1, max_length=20)
