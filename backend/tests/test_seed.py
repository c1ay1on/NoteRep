import io

from pypdf import PdfReader
from sqlalchemy import func, select
from sqlalchemy.orm import sessionmaker

from app import seed
from app.db import Base, make_engine
from app.models import Child, SchoolClass, Teacher, Work
from app.security import verify_pin


def test_seed_is_complete_and_repeatable(settings):
    engine = make_engine(settings.database_url)
    Base.metadata.create_all(engine)
    with sessionmaker(engine)() as db:
        code = seed.seed(db)
        assert seed.seed(db) == code
        counts = [db.scalar(select(func.count()).select_from(m)) for m in (Teacher, SchoolClass, Child, Work)]
        assert counts == [1, 1, 2, 4]
        assert verify_pin("1234", db.scalar(select(Teacher.pin_hash)))
        assert db.scalar(select(SchoolClass.name)) == "Demo 3B"
        for work in db.scalars(select(Work)):
            for data in (work.clean_pdf, work.transcript_child_pdf, work.transcript_adult_pdf):
                assert "demo data" in PdfReader(io.BytesIO(data)).pages[0].extract_text()
    engine.dispose()


def test_seed_command(monkeypatch, tmp_path, capsys):
    monkeypatch.setenv("DATABASE_URL", f"sqlite:///{tmp_path}/seed.db")
    seed.main()
    output = capsys.readouterr().out
    assert "PIN 1234" in output and "Asha: family code" in output and "Ravi: family code" in output
