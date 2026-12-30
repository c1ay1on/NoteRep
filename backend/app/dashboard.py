"""Server-rendered teacher dashboard under /teacher."""
import secrets
from pathlib import Path
from typing import Literal

from fastapi import APIRouter, Depends, Form, HTTPException, Request
from fastapi.responses import RedirectResponse
from fastapi.templating import Jinja2Templates
from pydantic import TypeAdapter, ValidationError
from sqlalchemy import func, select
from sqlalchemy.orm import Session

from . import schemas
from .clean import is_clean
from .deps import client_ip, get_db, limit_joins
from .models import Child, Comment, SchoolClass, Teacher, Work, as_utc
from .routers.works import comments_for, pdf_response, works_of
from .security import hash_pin, new_token, normalize_code, unique_code, verify_pin
from .trends import weekly_trend

router = APIRouter(prefix="/teacher", include_in_schema=False)
templates = Jinja2Templates(directory=Path(__file__).parent / "templates")

# Failed PIN logins allowed per 15 minutes. PINs are short and children know the class code.
LOGIN_WINDOW = 15 * 60
LOGIN_LIMIT_PER_IP = 5
LOGIN_LIMIT_PER_CLASS = 10


class LoginNeeded(Exception):
    pass


def csrf_token(request: Request) -> str:
    return request.session.setdefault("csrf", secrets.token_urlsafe(16))


def check_csrf(request: Request, csrf: str = Form("")) -> None:
    expected = request.session.get("csrf", "")
    if not expected or not secrets.compare_digest(csrf.encode(), expected.encode()):
        raise HTTPException(403, "This page has expired. Go back, reload and try again.")


def session_teacher(request: Request, db: Session = Depends(get_db)) -> Teacher:
    teacher = db.get(Teacher, request.session.get("teacher_id") or "")
    if teacher is None:
        raise LoginNeeded
    return teacher


def render(request: Request, name: str, status: int = 200, **context):
    context["csrf"] = csrf_token(request)
    response = templates.TemplateResponse(request, name, context, status_code=status)
    response.headers["Cache-Control"] = "private, no-store"
    response.headers["Content-Security-Policy"] = (
        "default-src 'self'; script-src 'self' https://cdn.jsdelivr.net; "
        "style-src 'self' https://fonts.googleapis.com; font-src https://fonts.gstatic.com; "
        "frame-ancestors 'none'; form-action 'self'"
    )
    return response


def see_other(url: str) -> RedirectResponse:
    return RedirectResponse(url, status_code=303)


def sign_in(request: Request, teacher: Teacher) -> None:
    request.session.clear()
    request.session["teacher_id"] = teacher.id


def own_child(db: Session, teacher: Teacher, child_id: str) -> tuple[Child, SchoolClass]:
    row = db.execute(
        select(Child, SchoolClass)
        .join(SchoolClass, SchoolClass.id == Child.class_id)
        .where(Child.id == child_id, SchoolClass.teacher_id == teacher.id)
    ).first()
    if row is None:
        raise HTTPException(404, "Not found")
    return row[0], row[1]


def own_work(db: Session, teacher: Teacher, work_id: str) -> Work:
    work = db.get(Work, work_id)
    if work is None:
        raise HTTPException(404, "Not found")
    own_child(db, teacher, work.child_id)
    return work


@router.get("")
def home(request: Request):
    if request.session.get("teacher_id"):
        return see_other("/teacher/class")
    return render(request, "home.html")


@router.post("/signup", dependencies=[Depends(check_csrf), Depends(limit_joins)])
def signup(
    request: Request,
    name: str = Form(""),
    pin: str = Form(""),
    class_name: str = Form(""),
    db: Session = Depends(get_db),
):
    try:
        body = schemas.TeacherCreate(name=name, pin=pin)
        class_name = TypeAdapter(schemas.Name).validate_python(class_name.strip() or "My class")
    except ValidationError:
        return render(request, "home.html", 422, signup_error="Enter a name and a PIN of 4 to 8 digits.")
    teacher = Teacher(name=body.name, pin_hash=hash_pin(body.pin), token=new_token())
    db.add(teacher)
    db.flush()
    db.add(SchoolClass(teacher_id=teacher.id, name=class_name, code=unique_code(db, SchoolClass.code)))
    db.commit()
    sign_in(request, teacher)
    return see_other("/teacher/class")


@router.post("/login", dependencies=[Depends(check_csrf)])
def login(request: Request, class_code: str = Form(""), pin: str = Form(""), db: Session = Depends(get_db)):
    code = normalize_code(class_code)[:12]
    limiter = request.app.state.limiter
    keys = {f"pin:{code}:{client_ip(request)}": LOGIN_LIMIT_PER_IP, f"pin:{code}": LOGIN_LIMIT_PER_CLASS}
    # Count the attempt first; a successful login is refunded below.
    if not all(limiter.allow(key, limit, LOGIN_WINDOW) for key, limit in keys.items()):
        return render(request, "home.html", 429, login_error="Too many tries. Wait 15 minutes.")
    teacher = db.scalar(
        select(Teacher).join(SchoolClass, SchoolClass.teacher_id == Teacher.id).where(SchoolClass.code == code)
    )
    db.commit()  # don't hold a connection while hashing
    if teacher is None or not verify_pin(pin[:8], teacher.pin_hash):
        return render(request, "home.html", 401, login_error="Class code or PIN is wrong.")
    for key in keys:
        limiter.refund(key)
    sign_in(request, teacher)
    return see_other("/teacher/class")


@router.post("/logout", dependencies=[Depends(check_csrf)])
def logout(request: Request):
    request.session.clear()
    return see_other("/teacher")


@router.get("/class")
def class_page(request: Request, teacher: Teacher = Depends(session_teacher), db: Session = Depends(get_db)):
    query = select(SchoolClass).where(SchoolClass.teacher_id == teacher.id).order_by(SchoolClass.name)
    classes = []
    for school_class in db.scalars(query):
        rows = db.execute(
            select(Child, func.count(Work.id), func.max(Work.created_at))
            .outerjoin(Work, Work.child_id == Child.id)
            .where(Child.class_id == school_class.id)
            .group_by(Child.id)
            .order_by(Child.first_name, Child.id)
        )
        children = [
            {"child": child, "work_count": count, "last": as_utc(last) if last else None}
            for child, count, last in rows
        ]
        classes.append({"school_class": school_class, "children": children})
    return render(request, "class.html", teacher=teacher, classes=classes)


@router.get("/children/{child_id}")
def child_page(
    request: Request,
    child_id: str,
    teacher: Teacher = Depends(session_teacher),
    db: Session = Depends(get_db),
):
    child, school_class = own_child(db, teacher, child_id)
    works = works_of(db, child.id)
    return render(
        request,
        "child.html",
        teacher=teacher,
        child=child,
        school_class=school_class,
        works=works,
        comments=comments_for(db, [work.id for work in works]),
        trend=weekly_trend(works),
    )


@router.get("/works/{work_id}/pdf/{kind}")
def work_pdf(
    work_id: str,
    kind: Literal["clean", "transcript_child", "transcript_adult"],
    teacher: Teacher = Depends(session_teacher),
    db: Session = Depends(get_db),
):
    return pdf_response(own_work(db, teacher, work_id), kind)


@router.post("/works/{work_id}/comments", dependencies=[Depends(check_csrf)])
def add_comment(
    work_id: str,
    text: str = Form(""),
    teacher: Teacher = Depends(session_teacher),
    db: Session = Depends(get_db),
):
    work = own_work(db, teacher, work_id)
    text = text.replace("\r\n", "\n").strip()
    if len(text) > 500 or not is_clean(text):
        raise HTTPException(422, "Comments can be up to 500 characters of plain text")
    if text:
        db.add(Comment(work_id=work.id, teacher_id=teacher.id, body=text))
        db.commit()
    return see_other(f"/teacher/children/{work.child_id}#work-{work.id}")
