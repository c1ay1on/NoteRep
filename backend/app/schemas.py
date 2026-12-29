"""Request bodies for the JSON API (snake_case, as in CONTRACT.md)."""
from typing import Annotated

from pydantic import AfterValidator, BaseModel, Field, StringConstraints

Name = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=80)]
Pin = Annotated[str, StringConstraints(pattern=r"^[0-9]{4,8}$")]
# Store first names only: anything after the first space is dropped.
FirstName = Annotated[Name, AfterValidator(lambda value: value.split()[0][:40])]


class TeacherCreate(BaseModel):
    name: Name
    pin: Pin


class ClassCreate(BaseModel):
    name: Name


class ChildJoin(BaseModel):
    class_code: str | None = Field(None, max_length=20)
    first_name: FirstName
    age: int = Field(ge=4, le=17)


class ParentJoin(BaseModel):
    family_code: str = Field(min_length=1, max_length=20)
