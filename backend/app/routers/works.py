"""Works: upload, list, PDFs, comments, and deleting a child's data."""
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, Request, Response
from sqlalchemy import delete, select
from sqlalchemy.orm import Session
from starlette.datastructures import UploadFile

from ..deps import Principal, get_db, get_principal, readable_child, readable_work, require
from ..models import Child, Comment, Parent, Teacher, Work, as_utc
from ..summary import parse_object, parse_summary, with_first_name, work_title, written_at

router = APIRouter(prefix="/api")

PDF_COLUMNS = {
    "clean": "clean_pdf",
    "transcript_child": "transcript_child_pdf",
    "transcript_adult": "transcript_adult_pdf",
}


async def upload_form(request: Request, _child: Child = Depends(require("child"))):
    """Parse multipart only after the token has been checked."""
    async with request.form(max_files=5, max_fields=5) as form:
        yield form


async def read_text(form, name: str) -> str:
    """meta and summary may arrive as a text field or as a JSON file part."""
    value = form.get(name)
    if isinstance(value, UploadFile):
        data = await value.read(1024 * 1024 + 1)
        if len(data) > 1024 * 1024:
            raise HTTPException(413, f"{name} is too large")
        try:
            return data.decode("utf-8")
        except UnicodeDecodeError:
            raise HTTPException(422, f"{name} must be UTF-8") from None
    if not isinstance(value, str):
        raise HTTPException(422, f"Missing part: {name}")
    return value


async def read_pdf(form, name: str, limit: int) -> bytes:
    value = form.get(name)
    if not isinstance(value, UploadFile):
        raise HTTPException(422, f"Missing file: {name}")
    data = await value.read(limit + 1)
    if len(data) > limit:
        raise HTTPException(413, f"{name} is larger than {limit // (1024 * 1024)} MB")
    if not data.startswith(b"%PDF-"):
        raise HTTPException(415, f"{name} is not a PDF")
    return data


async def upload_parts(request: Request, form=Depends(upload_form)) -> dict:
    limit = request.app.state.settings.max_pdf_bytes
    parts = {column: await read_pdf(form, column, limit) for column in PDF_COLUMNS.values()}
    parts["meta"] = parse_object("meta", await read_text(form, "meta"))
    parts["summary"] = parse_summary(await read_text(form, "summary"))
    return parts


@router.post("/works")
def create_work(
    child: Child = Depends(require("child")),
    parts: dict = Depends(upload_parts),
    db: Session = Depends(get_db),
):
    meta = with_first_name(parts.pop("meta"), child.first_name)
    work = Work(child_id=child.id, title=work_title(meta), created_at=written_at(meta), meta=meta, **parts)
    db.add(work)
    db.commit()
    return {"work_id": work.id}


def comments_for(db: Session, work_ids: list[str]) -> dict[str, list[dict]]:
    """Comments grouped by work, oldest first."""
    grouped: dict[str, list[dict]] = {work_id: [] for work_id in work_ids}
    rows = db.execute(
        select(Comment, Teacher.name)
        .join(Teacher, Teacher.id == Comment.teacher_id)
        .where(Comment.work_id.in_(work_ids))
        .order_by(Comment.created_at, Comment.id)
    )
    for comment, teacher_name in rows:
        grouped[comment.work_id].append(
            {
                "comment_id": comment.id,
                "teacher_name": teacher_name,
                "text": comment.body,
                "created_at": as_utc(comment.created_at).isoformat(),
            }
        )
    return grouped


def works_of(db: Session, child_id: str) -> list[Work]:
    query = select(Work).where(Work.child_id == child_id).order_by(Work.created_at.desc(), Work.id.desc())
    return list(db.scalars(query))


@router.get("/works")
def list_works(
    child_id: str | None = None,
    principal: Principal = Depends(get_principal),
    db: Session = Depends(get_db),
):
    if child_id is None:
        if principal.role == "teacher":
            raise HTTPException(422, "child_id is required")
        child_id = principal.user.id if principal.role == "child" else principal.user.child_id
    child = readable_child(db, principal, child_id)
    works = works_of(db, child.id)
    comments = comments_for(db, [work.id for work in works])
    return [
        {
            "work_id": work.id,
            "child_id": work.child_id,
            "title": work.title,
            "created_at": as_utc(work.created_at).isoformat(),
            "meta": work.meta,
            "summary": work.summary,
            "comments": comments[work.id],
        }
        for work in works
    ]


def pdf_response(work: Work, kind: str) -> Response:
    return Response(
        getattr(work, PDF_COLUMNS[kind]),
        media_type="application/pdf",
        headers={
            "Content-Disposition": f'inline; filename="{kind}-{work.id}.pdf"',
            "Cache-Control": "private, no-store",
            "X-Content-Type-Options": "nosniff",
        },
    )


@router.get("/works/{work_id}/pdf/{kind}")
def get_pdf(
    work_id: str,
    kind: Literal["clean", "transcript_child", "transcript_adult"],
    principal: Principal = Depends(get_principal),
    db: Session = Depends(get_db),
):
    return pdf_response(readable_work(db, principal, work_id), kind)


@router.get("/works/{work_id}/comments")
def get_comments(work_id: str, principal: Principal = Depends(get_principal), db: Session = Depends(get_db)):
    work = readable_work(db, principal, work_id)
    return comments_for(db, [work.id])[work.id]


@router.delete("/children/{child_id}", status_code=204)
def delete_child(child_id: str, principal: Principal = Depends(get_principal), db: Session = Depends(get_db)):
    """Child or parent only: removes the child, their works, comments and parent links."""
    if principal.role == "teacher":
        raise HTTPException(403, "Only the child or a parent can delete this")
    child = readable_child(db, principal, child_id)
    work_ids = select(Work.id).where(Work.child_id == child.id)
    db.execute(delete(Comment).where(Comment.work_id.in_(work_ids)))
    db.execute(delete(Work).where(Work.child_id == child.id))
    db.execute(delete(Parent).where(Parent.child_id == child.id))
    db.execute(delete(Child).where(Child.id == child.id))
    db.commit()
