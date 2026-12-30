"""Demo data for the hackathon: python -m app.seed

Creates a demo teacher (PIN 1234), class "Demo 3B", two children and, for each child,
two works a week apart so the trend charts have something to show.
Safe to run twice. Uses DATABASE_URL, like the server.
"""
import io
from datetime import timedelta

from reportlab.lib.pagesizes import A4
from reportlab.pdfgen import canvas
from sqlalchemy import select
from sqlalchemy.orm import Session, sessionmaker

from .config import Settings
from .db import Base, make_engine
from .models import Child, Parent, SchoolClass, Teacher, Work, utcnow
from .security import hash_pin, new_token, unique_code

TEACHER_NAME = "Demo Teacher"
CLASS_NAME = "Demo 3B"
PIN = "1234"

# {(first name, age): [(title, days ago, written, meant, edit counts)]}; sentences from CONTRACT.md
DEMO = {
    ("Asha", 8): [
        ("A card for Dad", 8, "I wud ask my Dad to get pen and mak a card",
         "I would ask my Dad to get a pen and make a card",
         {"PHONETIC": 1, "MISSING_WORD": 2, "MISSING_LETTER": 1}),
        ("My birthday", 1, "when I was playingon my birthday", "when I was playing on my birthday",
         {"SPLIT_MERGED_WORDS": 1}),
    ],
    ("Ravi", 9): [
        ("The storm", 9, "a tor nado struck and it was not big enoph",
         "a tornado struck and it was not big enough", {"JOINED_SPLIT_WORD": 1, "PHONETIC": 1}),
        ("The park", 2, "the bog ran to the bark", "the dog ran to the park", {"REVERSAL": 2}),
    ],
}


def make_pdf(heading: str, lines: list[str]) -> bytes:
    buffer = io.BytesIO()
    page = canvas.Canvas(buffer, pagesize=A4)
    width, height = A4
    page.setTitle(heading)
    page.setFont("Helvetica-Bold", 18)
    page.drawString(48, height - 60, heading)
    page.setFont("Helvetica", 14)
    y = height - 118
    for line in lines:
        page.setStrokeGray(0.8)
        page.line(48, y - 4, width - 48, y - 4)
        page.drawString(48, y, line)
        y -= 48
    page.setFont("Helvetica", 9)
    page.drawString(48, 36, "NoteRep demo data. Observations only, not a diagnosis.")
    page.save()
    return buffer.getvalue()


def make_work(child: Child, title: str, days: int, written: str, meant: str, counts: dict) -> Work:
    date = utcnow() - timedelta(days=days)
    header = f"{title} - {child.first_name}"
    changes = [f"{name.replace('_', ' ').lower()}: {n}" for name, n in counts.items()]
    return Work(
        child_id=child.id,
        title=title,
        created_at=date,
        meta={"title": title, "child_name": child.first_name, "date_iso": date.date().isoformat()},
        summary={"counts": counts, "low_confidence_words": [], "word_count": len(meant.split())},
        clean_pdf=make_pdf(header, [meant]),
        transcript_child_pdf=make_pdf(header, ["You wrote:", written, "We read it as:", meant]),
        transcript_adult_pdf=make_pdf(header, ["Written:", written, "Read as:", meant, *changes]),
    )


def seed(db: Session) -> str:
    """Create the demo data if missing. Returns the class code."""
    existing = db.scalar(
        select(SchoolClass.code)
        .join(Teacher, Teacher.id == SchoolClass.teacher_id)
        .where(Teacher.name == TEACHER_NAME, SchoolClass.name == CLASS_NAME)
    )
    if existing:
        return existing

    teacher = Teacher(name=TEACHER_NAME, pin_hash=hash_pin(PIN), token=new_token())
    db.add(teacher)
    db.flush()
    school_class = SchoolClass(teacher_id=teacher.id, name=CLASS_NAME, code=unique_code(db, SchoolClass.code))
    db.add(school_class)
    db.flush()
    for (name, age), works in DEMO.items():
        child = Child(
            class_id=school_class.id, first_name=name, age=age, token=new_token(),
            family_code=unique_code(db, Child.family_code),
        )
        db.add(child)
        db.flush()
        db.add(Parent(child_id=child.id, token=new_token()))
        db.add_all([make_work(child, *work) for work in works])
    db.commit()
    return school_class.code


def main() -> None:
    engine = make_engine(Settings.from_env().database_url)
    Base.metadata.create_all(engine)
    with sessionmaker(engine)() as db:
        code = seed(db)
        print(f"Dashboard login: class code {code}, PIN {PIN}")
        children = db.scalars(
            select(Child).join(SchoolClass, SchoolClass.id == Child.class_id)
            .where(SchoolClass.code == code).order_by(Child.first_name)
        )
        for child in children:
            print(f"  {child.first_name}: family code {child.family_code}")
    engine.dispose()


if __name__ == "__main__":
    main()
