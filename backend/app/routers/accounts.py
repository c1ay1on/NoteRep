"""Teachers, classes, and the child and parent join endpoints."""
from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import select
from sqlalchemy.orm import Session

from .. import schemas
from ..deps import get_db, limit_joins, require
from ..models import Child, Parent, SchoolClass, Teacher
from ..security import hash_pin, new_token, normalize_code, unique_code

router = APIRouter(prefix="/api")


@router.post("/teachers", dependencies=[Depends(limit_joins)])
def create_teacher(body: schemas.TeacherCreate, db: Session = Depends(get_db)):
    teacher = Teacher(name=body.name, pin_hash=hash_pin(body.pin), token=new_token())
    db.add(teacher)
    db.commit()
    return {"teacher_id": teacher.id, "teacher_token": teacher.token}


@router.post("/classes")
def create_class(
    body: schemas.ClassCreate,
    teacher: Teacher = Depends(require("teacher")),
    db: Session = Depends(get_db),
):
    school_class = SchoolClass(teacher_id=teacher.id, name=body.name, code=unique_code(db, SchoolClass.code))
    db.add(school_class)
    db.commit()
    return {"class_id": school_class.id, "class_code": school_class.code}


@router.post("/children/join", dependencies=[Depends(limit_joins)])
def join_child(body: schemas.ChildJoin, db: Session = Depends(get_db)):
    class_id = None
    if body.class_code and body.class_code.strip():
        code = normalize_code(body.class_code)
        class_id = db.scalar(select(SchoolClass.id).where(SchoolClass.code == code))
        if class_id is None:
            raise HTTPException(404, "Unknown class code")
    child = Child(
        class_id=class_id,
        first_name=body.first_name,
        age=body.age,
        token=new_token(),
        family_code=unique_code(db, Child.family_code),
    )
    db.add(child)
    db.commit()
    return {"child_id": child.id, "child_token": child.token, "family_code": child.family_code}


@router.post("/parents/join", dependencies=[Depends(limit_joins)])
def join_parent(body: schemas.ParentJoin, db: Session = Depends(get_db)):
    code = normalize_code(body.family_code)
    child = db.scalar(select(Child).where(Child.family_code == code))
    if child is None:
        raise HTTPException(404, "Unknown family code")
    parent = Parent(child_id=child.id, token=new_token())
    db.add(parent)
    db.commit()
    return {"parent_token": parent.token, "child_id": child.id, "first_name": child.first_name}
