import re
from datetime import datetime, timezone

import pytest
from conftest import PDF, School

from app.models import Work
from app.refine_schemas import EditType
from app.trends import LABELS, weekly_trend


def csrf(client, url="/teacher"):
    return re.search(r'name="csrf" value="([^"]+)"', client.get(url).text).group(1)


def sign_up(client, name="Ms Rao", pin="2468", class_name="3B"):
    data = {"name": name, "pin": pin, "class_name": class_name, "csrf": csrf(client)}
    response = client.post("/teacher/signup", data=data)
    assert response.status_code == 200 and response.url.path == "/teacher/class"
    return re.search(r'class="code">([A-Z2-9]{6})<', response.text).group(1)


def log_out(client):
    client.post("/teacher/logout", data={"csrf": csrf(client, "/teacher/class")})


def log_in(client, code, pin):
    return client.post("/teacher/login", data={"class_code": code, "pin": pin, "csrf": csrf(client)})


@pytest.fixture
def classroom(client):
    """A signed-in dashboard teacher with one child who has one work."""
    code = sign_up(client)
    school = School(client)
    child = school.child(code, "Asha")
    work = school.upload(child["child_token"], meta={"title": "<b>Card</b>"}).json()["work_id"]
    return {"code": code, "child": child, "work": work}


def test_signup_shows_code_and_copy_button(client):
    code = sign_up(client)
    page = client.get("/teacher/class")
    assert f'data-copy="{code}"' in page.text and "Lexend" in page.text
    assert "script-src 'self'" in page.headers["content-security-policy"]
    assert client.get("/teacher").url.path == "/teacher/class"


def test_signup_validation(client):
    data = {"name": "T", "pin": "12", "csrf": csrf(client)}
    assert client.post("/teacher/signup", data=data).status_code == 422


def test_login_and_logout(client):
    code = sign_up(client)
    log_out(client)
    assert client.get("/teacher/class").url.path == "/teacher"
    assert log_in(client, code, "0000").status_code == 401
    assert log_in(client, code.lower(), "2468").url.path == "/teacher/class"
    response = client.post(
        "/teacher/logout", data={"csrf": csrf(client, "/teacher/class")}, follow_redirects=False
    )
    assert "httponly" in response.headers["set-cookie"].lower()


def test_pin_guessing_is_locked_out(client):
    code = sign_up(client)
    log_out(client)
    assert [log_in(client, code, "0000").status_code for _ in range(5)] == [401] * 5
    assert log_in(client, code, "2468").status_code == 429


def test_forged_session_cookie_is_ignored(client):
    client.cookies.set("noterep_teacher", "eyJ0ZWFjaGVyX2lkIjoiMSJ9.forged.sig")
    assert client.get("/teacher/class").url.path == "/teacher"


def test_posts_need_csrf_token(client):
    assert client.post("/teacher/signup", data={"name": "T", "pin": "1234"}).status_code == 403
    assert client.post("/teacher/login", data={"class_code": "A", "pin": "1234"}).status_code == 403


def test_class_page_lists_children(client, classroom):
    School(client).child(classroom["code"], "Ravi")
    page = client.get("/teacher/class").text
    assert "Asha" in page and "1 work\n" in page and "0 works" in page and "no activity yet" in page


def test_child_page(client, classroom):
    page = client.get(f"/teacher/children/{classroom['child']['child_id']}").text
    for text in ("Clean Page", "Child Transcript", "Adult Transcript", "observations, not a diagnosis",
                 "Letter reversals", "chart.umd.min.js"):
        assert text in page
    assert "<b>Card</b>" not in page and "&lt;b&gt;Card&lt;/b&gt;" in page


@pytest.mark.parametrize("kind", ["clean", "transcript_child", "transcript_adult"])
def test_pdfs_open_inline_with_session(client, classroom, kind):
    response = client.get(f"/teacher/works/{classroom['work']}/pdf/{kind}")
    assert response.content == PDF + f"{kind}_pdf".encode()
    assert response.headers["content-disposition"].startswith("inline")


def test_comment_is_saved_and_returned_by_api(client, classroom):
    url = f"/teacher/works/{classroom['work']}/comments"
    token = csrf(client, "/teacher/class")
    page = client.post(url, data={"text": " Great spacing! ", "csrf": token})
    assert "Great spacing!" in page.text
    assert client.post(url, data={"text": "x" * 501, "csrf": token}).status_code == 422
    assert client.post(url, data={"text": "no token"}).status_code == 403
    headers = School.auth(classroom["child"]["child_token"])
    comments = client.get("/api/works", headers=headers).json()[0]["comments"]
    assert [c["text"] for c in comments] == ["Great spacing!"]


def test_other_teachers_see_nothing(client, classroom):
    log_out(client)
    sign_up(client, "Other")
    token = csrf(client, "/teacher/class")
    assert client.get(f"/teacher/children/{classroom['child']['child_id']}").status_code == 404
    assert client.get(f"/teacher/works/{classroom['work']}/pdf/clean").status_code == 404
    url = f"/teacher/works/{classroom['work']}/comments"
    assert client.post(url, data={"text": "hi", "csrf": token}).status_code == 404


def test_pages_need_login(client, classroom):
    client.cookies.clear()
    for url in ("/teacher/class", f"/teacher/children/{classroom['child']['child_id']}",
                f"/teacher/works/{classroom['work']}/pdf/clean"):
        response = client.get(url, follow_redirects=False)
        assert response.status_code == 303 and response.headers["location"] == "/teacher"


def test_static_files(client):
    assert client.get("/static/style.css").status_code == 200
    assert client.get("/static/dashboard.js").status_code == 200


def test_weekly_trend_counts_and_gaps():
    def work(day, counts):
        return Work(created_at=datetime(2026, 12, day, tzinfo=timezone.utc), summary={"counts": counts})

    trend = weekly_trend([work(1, {"REVERSAL": 2}), work(3, {"REVERSAL": 1}), work(15, {"PHONETIC": 4})])
    assert trend["weeks"] == ["30 Nov", "7 Dec", "14 Dec"] and trend["works"] == [2, 0, 1]
    assert {s["label"]: s["counts"] for s in trend["series"]} == {
        "Letter reversals": [3, None, 0],
        "Sound-based spellings": [0, None, 4],
    }
    assert set(LABELS) == set(EditType)
    assert weekly_trend([])["series"] == []
