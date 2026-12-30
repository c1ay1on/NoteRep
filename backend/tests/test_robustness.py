"""Regressions for hostile or unlucky input and for concurrency."""
import json
import logging
from concurrent.futures import ThreadPoolExecutor

import httpx
import pytest
from conftest import PDF_FIELDS, PDF, School
from sqlalchemy.exc import OperationalError
from test_dashboard import csrf, log_out, sign_up
from test_refine import GOOD, INPUT, RULE, groq_reply, token

from app import dashboard

JSON = {"Content-Type": "application/json"}


@pytest.mark.parametrize(
    "url, body",
    [
        ("/api/children/join", '{"first_name": "\\u001c", "age": 8}'),
        ("/api/children/join", '{"first_name": "\\ud800", "age": 8}'),
        ("/api/children/join", '{"first_name": "A\\u0000", "age": 8}'),
        ("/api/children/join", '{"first_name": "A", "age": NaN}'),
        ("/api/children/join", '{"class_code": "\\u0000", "first_name": "A", "age": 8, "x": 1}'),
        ("/api/parents/join", '{"family_code": "\\u0000"}'),
        ("/api/teachers", '{"name": "\\u0000", "pin": "1234"}'),
    ],
)
def test_unstorable_json_is_rejected(client, url, body):
    assert client.post(url, content=body, headers=JSON).status_code == 422


def test_nul_in_urls_is_rejected(client, school):
    headers = school.auth(school.child()["child_token"])
    for url in ("/api/works?child_id=%00", "/api/works/%00/comments"):
        assert client.get(url, headers=headers).status_code == 400
    assert client.delete("/api/children/%00", headers=headers).status_code == 400


@pytest.mark.parametrize(
    "meta, summary",
    [
        ('{"x": NaN}', "{}"),
        ('{"x": 1e400}', "{}"),
        ('{"x": "\\ud800"}', "{}"),
        ('{"title": "a\\u0000"}', "{}"),
        ('{"x": ' + "[" * 100 + "]" * 100 + "}", "{}"),
        ("{}", '{"low_confidence_words": ["\\ud800"]}'),
        ("{}", '{"word_count": 99999999999999999999}'),
    ],
)
def test_bad_upload_cannot_poison_the_list(client, school, meta, summary):
    headers = school.auth(school.child()["child_token"])
    files = {k: (k, PDF, "application/pdf") for k in PDF_FIELDS}
    data = {"meta": meta, "summary": summary}
    assert client.post("/api/works", data=data, files=files, headers=headers).status_code == 422
    assert client.get("/api/works", headers=headers).json() == []


def test_validation_errors_do_not_echo_input(client):
    response = client.post("/api/children/join", json={"first_name": "Secretname", "age": "x"})
    assert response.status_code == 422 and "Secretname" not in response.text


def test_database_errors_do_not_log_content(client, caplog, monkeypatch):
    def fail(*_args, **_kwargs):
        raise OperationalError("select", {}, Exception("a secret story"))

    monkeypatch.setattr("sqlalchemy.orm.Session.commit", fail)
    with caplog.at_level(logging.ERROR):
        response = client.post("/api/teachers", json={"name": "T", "pin": "1234"})
    assert response.status_code == 500
    assert "database error" in caplog.text and "secret story" not in caplog.text


@pytest.mark.parametrize("extra", ['"extra": NaN', '"extra": "\\ud800"'])
def test_refine_rejects_what_it_cannot_echo(client, school, extra):
    headers = school.auth(school.child()["child_token"]) | JSON
    rule = json.dumps(RULE)[:-1] + ", " + extra + "}"
    body = '{"engine_input": ' + json.dumps(INPUT) + ', "rule_correction": ' + rule + "}"
    assert client.post("/api/intent/refine", content=body, headers=headers).status_code == 422


def test_no_database_connection_is_held_while_waiting_for_groq(make_client):
    client = make_client(groq_api_key="k")
    pool = client.app.state.session_factory.kw["bind"].pool
    held = []

    def handler(_request):
        held.append(pool.checkedout())
        return groq_reply(json.dumps(GOOD))

    client.app.state.groq_transport = httpx.MockTransport(handler)
    school = School(client)
    headers = school.auth(school.child()["child_token"])
    body = {"engine_input": INPUT, "rule_correction": RULE}
    assert client.post("/api/intent/refine", json=body, headers=headers).status_code == 200
    assert held == [0]


def _reply_with(run_client, tokens, rule=RULE):
    run_client.app.state.groq_transport = httpx.MockTransport(
        lambda _: groq_reply(json.dumps({**GOOD, "tokens": tokens}))
    )
    school = School(run_client)
    headers = school.auth(school.child()["child_token"])
    body = {"engine_input": INPUT, "rule_correction": rule}
    return run_client.post("/api/intent/refine", json=body, headers=headers).json()


@pytest.mark.parametrize(
    "tokens",
    [
        [token("bog", "bog", ["SPLIT_MERGED_WORDS"]), token("big", "bog", ["SPLIT_MERGED_WORDS"])],
        [token("bog", "bog", ["SPLIT_MERGED_WORDS"]), token("go", "bog", ["SPLIT_MERGED_WORDS"])],
        [token("bog big", "bog", ["OTHER"])],
        [token("not", None, ["MISSING_WORD"]), token("bog")],
    ],
)
def test_refine_cannot_add_words(make_client, tokens):
    rule = {"original_text": "bog", "tokens": [token("bog")], "corrected_text": "bog", "source": "rules"}
    result = _reply_with(make_client(groq_api_key="k"), tokens, rule)
    assert result == rule


def test_parallel_pin_guesses_respect_the_limit(client, monkeypatch):
    code = sign_up(client)
    log_out(client)
    checked = []
    real = dashboard.verify_pin
    monkeypatch.setattr(dashboard, "verify_pin", lambda *a: checked.append(1) or real(*a))
    data = {"class_code": code, "pin": "0000", "csrf": csrf(client)}
    with ThreadPoolExecutor(20) as pool:
        list(pool.map(lambda _: client.post("/teacher/login", data=data), range(20)))
    assert len(checked) <= dashboard.LOGIN_LIMIT_PER_IP


def test_successful_logins_are_not_counted(client):
    code = sign_up(client)
    for _ in range(8):
        log_out(client)
        data = {"class_code": code, "pin": "2468", "csrf": csrf(client)}
        assert client.post("/teacher/login", data=data).url.path == "/teacher/class"
