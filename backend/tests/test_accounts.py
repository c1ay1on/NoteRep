import re

from app.config import normalize_database_url
from app.ratelimit import RateLimiter
from app.security import CODE_ALPHABET, hash_pin, new_code, new_token, normalize_code, verify_pin


def test_health(client):
    assert client.get("/health").json() == {"status": "ok"}


def test_codes_are_six_unambiguous_characters():
    assert not set("0O1I") & set(CODE_ALPHABET)
    for _ in range(500):
        assert re.fullmatch(f"[{CODE_ALPHABET}]{{6}}", new_code())
    assert normalize_code(" ab2-cd 3 ") == "AB2CD3"


def test_tokens_are_long_url_safe_and_unique():
    tokens = {new_token() for _ in range(100)}
    assert len(tokens) == 100
    assert all(re.fullmatch(r"[A-Za-z0-9_-]{43}", t) for t in tokens)


def test_pin_hashing():
    hashed = hash_pin("1234")
    assert hashed != "1234" and verify_pin("1234", hashed)
    assert not verify_pin("4321", hashed)


def test_database_url_normalisation():
    internal = normalize_database_url("postgres://u:p@dpg-abc123-a/db")
    assert internal == "postgresql+psycopg://u:p@dpg-abc123-a/db"
    external = normalize_database_url("postgresql://u:p@dpg-abc.oregon-postgres.render.com/db")
    assert external.startswith("postgresql+psycopg://") and external.endswith("?sslmode=require")
    kept = normalize_database_url("postgres://u:p@db.example.com/x?sslmode=verify-full")
    assert "sslmode=verify-full" in kept and "sslmode=require" not in kept
    assert "sslmode" not in normalize_database_url("postgres://u:p@localhost:5432/x")
    assert normalize_database_url("sqlite:///a.db") == "sqlite:///a.db"


def test_teacher_and_class(school):
    teacher = school.teacher()
    assert set(teacher) == {"teacher_id", "teacher_token"}
    created = school.school_class(teacher["teacher_token"])
    assert set(created) == {"class_id", "class_code"} and len(created["class_code"]) == 6


def test_bad_pin_rejected(client):
    for pin in ("12", "abcd", "123456789", ""):
        assert client.post("/api/teachers", json={"name": "T", "pin": pin}).status_code == 422


def test_create_class_needs_teacher_token(client, school):
    body = {"name": "3B"}
    assert client.post("/api/classes", json=body).status_code == 401
    assert client.post("/api/classes", json=body, headers=school.auth("nope")).status_code == 401
    child = school.child()
    response = client.post("/api/classes", json=body, headers=school.auth(child["child_token"]))
    assert response.status_code == 403


def test_child_join_with_and_without_class(client, school):
    created = school.school_class(school.teacher()["teacher_token"])
    child = school.child(created["class_code"].lower())
    assert set(child) == {"child_id", "child_token", "family_code"}
    assert len(child["family_code"]) == 6
    school.child()  # class is optional
    bad = {"class_code": "ZZZZZZ", "first_name": "A", "age": 8}
    assert client.post("/api/children/join", json=bad).status_code == 404


def test_only_first_name_is_stored(school):
    child = school.child(first_name="  Asha Kulkarni ")
    assert school.parent(child["family_code"])["first_name"] == "Asha"


def test_child_join_validation(client):
    for body in ({"first_name": "  ", "age": 8}, {"first_name": "A", "age": 40}, {"age": 8}):
        assert client.post("/api/children/join", json=body).status_code == 422


def test_parent_join(client, school):
    child = school.child()
    parent = school.parent(child["family_code"])
    assert parent["child_id"] == child["child_id"] and parent["parent_token"]
    assert client.post("/api/parents/join", json={"family_code": "ZZZZZZ"}).status_code == 404


def test_join_endpoints_are_rate_limited(make_client):
    client = make_client(join_limit_per_ip=3)
    body = {"family_code": "ZZZZZZ"}
    codes = [client.post("/api/parents/join", json=body).status_code for _ in range(4)]
    assert codes == [404, 404, 404, 429]
    response = client.post("/api/children/join", json={"first_name": "A", "age": 8})
    assert response.status_code == 429 and response.headers["retry-after"] == "60"


def test_limiter_window_expires():
    now = [0.0]
    limiter = RateLimiter(clock=lambda: now[0])
    assert limiter.allow("k", 1, 60) and not limiter.allow("k", 1, 60)
    now[0] = 61
    assert limiter.allow("k", 1, 60)


def test_large_json_body_rejected(client):
    body = {"family_code": "A" * (2 * 1024 * 1024)}
    assert client.post("/api/parents/join", json=body).status_code == 413
