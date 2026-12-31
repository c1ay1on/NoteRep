import json

import pytest
from conftest import PDF, PDF_FIELDS, SUMMARY, School
from sqlalchemy import func, select

from app.models import Child, Comment, Parent, Teacher, Work


@pytest.fixture
def world(school):
    """Two classes; Asha (class A) has a parent and one work, Ravi (class B) has one work."""
    teacher_a, teacher_b = school.teacher("A"), school.teacher("B")
    class_a = school.school_class(teacher_a["teacher_token"], "A")
    class_b = school.school_class(teacher_b["teacher_token"], "B")
    asha = school.child(class_a["class_code"], "Asha")
    ravi = school.child(class_b["class_code"], "Ravi")
    return {
        "teacher_a": teacher_a["teacher_token"],
        "teacher_b": teacher_b["teacher_token"],
        "asha": asha,
        "ravi": ravi,
        "asha_parent": school.parent(asha["family_code"])["parent_token"],
        "ravi_parent": school.parent(ravi["family_code"])["parent_token"],
        "asha_work": school.upload(asha["child_token"]).json()["work_id"],
        "ravi_work": school.upload(ravi["child_token"]).json()["work_id"],
    }


def count(client, model):
    with client.app.state.session_factory() as db:
        return db.scalar(select(func.count()).select_from(model))


def test_upload_and_list(client, school):
    child = school.child()
    token = child["child_token"]
    meta = {"title": " Birthday ", "date_iso": "2026-03-01", "child_name": "Asha Kulkarni"}
    older = school.upload(token, meta=meta).json()["work_id"]
    newer = school.upload(token, meta={}).json()["work_id"]
    listing = client.get(f"/api/works?child_id={child['child_id']}", headers=school.auth(token)).json()
    assert [w["work_id"] for w in listing] == [newer, older]
    assert listing[0]["title"] == "Untitled work"
    assert listing[1]["title"] == "Birthday"
    assert listing[1]["created_at"].startswith("2026-03-01")
    assert listing[1]["meta"]["child_name"] == "Asha"
    assert listing[1]["summary"] == SUMMARY and listing[1]["comments"] == []
    # child_id may be left out by a child
    assert len(client.get("/api/works", headers=school.auth(token)).json()) == 2


def test_upload_accepts_json_file_parts_and_camel_case_summary(client, school):
    token = school.child()["child_token"]
    files = {k: (f"{k}.pdf", PDF, "application/pdf") for k in PDF_FIELDS}
    files["meta"] = ("meta.json", json.dumps({"title": "T", "dateIso": "2026-01-02"}), "application/json")
    files["summary"] = (
        "summary.json",
        json.dumps({"counts": {"REVERSAL": 1}, "lowConfidenceWords": ["a"], "wordCount": 3}),
        "application/json",
    )
    assert client.post("/api/works", files=files, headers=school.auth(token)).status_code == 200
    work = client.get("/api/works", headers=school.auth(token)).json()[0]
    assert work["summary"]["word_count"] == 3 and work["summary"]["low_confidence_words"] == ["a"]


def test_upload_validation(school):
    token = school.child()["child_token"]
    assert school.upload(token, summary={"counts": {"NOPE": 1}}).status_code == 422
    assert school.upload(token, meta=[1]).status_code == 422
    missing = {"clean_pdf": ("c.pdf", PDF, "application/pdf")}
    assert school.upload(token, files=missing).status_code == 422
    html = {k: (f"{k}.pdf", b"<html>", "application/pdf") for k in PDF_FIELDS}
    assert school.upload(token, files=html).status_code == 415


@pytest.mark.parametrize("field", PDF_FIELDS)
def test_each_file_is_limited(make_client, field):
    school = School(make_client(max_pdf_bytes=1000))
    token = school.child()["child_token"]
    exact = {k: (k, PDF.ljust(1000, b" "), "application/pdf") for k in PDF_FIELDS}
    assert school.upload(token, files=exact).status_code == 200
    exact[field] = (field, PDF.ljust(1001, b" "), "application/pdf")
    assert school.upload(token, files=exact).status_code == 413


def test_default_limit_is_10_mb(school):
    assert school.client.app.state.settings.max_pdf_bytes == 10 * 1024 * 1024
    token = school.child()["child_token"]
    files = {k: (k, PDF, "application/pdf") for k in PDF_FIELDS}
    files["clean_pdf"] = ("c", PDF.ljust(10 * 1024 * 1024 + 1, b" "), "application/pdf")
    assert school.upload(token, files=files).status_code == 413


def test_huge_upload_is_cut_off(make_client):
    school = School(make_client(max_pdf_bytes=1000))
    token = school.child()["child_token"]
    files = {k: (k, PDF.ljust(2 * 1024 * 1024, b" "), "application/pdf") for k in PDF_FIELDS}
    assert school.upload(token, files=files).status_code == 413

    def chunks():  # no Content-Length header
        for _ in range(8):
            yield b"x" * (512 * 1024)

    headers = school.auth(token) | {"Content-Type": "multipart/form-data; boundary=x"}
    assert school.client.post("/api/works", content=chunks(), headers=headers).status_code in (400, 413)


def test_only_children_upload(client, school, world):
    for token in (world["teacher_a"], world["asha_parent"]):
        assert school.upload(token).status_code == 403
    assert client.post("/api/works").status_code == 401


@pytest.mark.parametrize("kind", ["clean", "transcript_child", "transcript_adult"])
def test_pdf_download(client, school, world, kind):
    url = f"/api/works/{world['asha_work']}/pdf/{kind}"
    for token in (world["asha"]["child_token"], world["asha_parent"], world["teacher_a"]):
        response = client.get(url, headers=school.auth(token))
        assert response.status_code == 200
        assert response.headers["content-type"] == "application/pdf"
        assert response.headers["content-disposition"].startswith("inline")
        assert response.content == PDF + f"{kind}_pdf".encode()


def test_unknown_kind_and_work(client, school, world):
    headers = school.auth(world["asha"]["child_token"])
    assert client.get(f"/api/works/{world['asha_work']}/pdf/other", headers=headers).status_code == 422
    assert client.get("/api/works/missing/pdf/clean", headers=headers).status_code == 404


def test_nobody_reads_another_childs_work(client, school, world):
    asha_id = world["asha"]["child_id"]
    outsiders = (world["ravi"]["child_token"], world["ravi_parent"], world["teacher_b"])
    for token in outsiders:
        headers = school.auth(token)
        for url in (
            f"/api/works?child_id={asha_id}",
            f"/api/works/{world['asha_work']}/pdf/clean",
            f"/api/works/{world['asha_work']}/comments",
        ):
            assert client.get(url, headers=headers).status_code == 404, url


def test_list_rules(client, school, world):
    url = f"/api/works?child_id={world['asha']['child_id']}"
    for token in (world["asha_parent"], world["teacher_a"]):
        assert len(client.get(url, headers=school.auth(token)).json()) == 1
    assert client.get(url).status_code == 401
    assert client.get("/api/works", headers=school.auth(world["teacher_a"])).status_code == 422
    assert len(client.get("/api/works", headers=school.auth(world["asha_parent"])).json()) == 1


def test_teacher_cannot_read_child_without_class(client, school, world):
    loner = school.child()
    school.upload(loner["child_token"])
    url = f"/api/works?child_id={loner['child_id']}"
    assert client.get(url, headers=school.auth(world["teacher_a"])).status_code == 404


def test_comments_are_returned(client, school, world):
    with client.app.state.session_factory() as db:
        teacher = db.scalar(select(Teacher).where(Teacher.token == world["teacher_a"]))
        db.add(Comment(work_id=world["asha_work"], teacher_id=teacher.id, body="Lovely spacing"))
        db.commit()
    headers = school.auth(world["asha"]["child_token"])
    comments = client.get(f"/api/works/{world['asha_work']}/comments", headers=headers).json()
    assert [(c["teacher_name"], c["text"]) for c in comments] == [("A", "Lovely spacing")]
    assert client.get("/api/works", headers=headers).json()[0]["comments"] == comments


@pytest.mark.parametrize("who", ["child", "parent"])
def test_delete_child_removes_everything(client, school, world, who):
    token = world["asha"]["child_token"] if who == "child" else world["asha_parent"]
    with client.app.state.session_factory() as db:
        teacher = db.scalar(select(Teacher).where(Teacher.token == world["teacher_a"]))
        db.add(Comment(work_id=world["asha_work"], teacher_id=teacher.id, body="x"))
        db.commit()
    url = f"/api/children/{world['asha']['child_id']}"
    assert client.delete(url, headers=school.auth(token)).status_code == 204
    # Only Ravi's data is left.
    assert [count(client, m) for m in (Child, Parent, Work, Comment)] == [1, 1, 1, 0]
    assert client.get("/api/works", headers=school.auth(world["asha"]["child_token"])).status_code == 401


def test_delete_child_is_protected(client, school, world):
    url = f"/api/children/{world['asha']['child_id']}"
    assert client.delete(url).status_code == 401
    assert client.delete(url, headers=school.auth(world["teacher_a"])).status_code == 403
    for token in (world["ravi"]["child_token"], world["ravi_parent"]):
        assert client.delete(url, headers=school.auth(token)).status_code == 404
    assert count(client, Child) == 2
