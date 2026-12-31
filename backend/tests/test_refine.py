import asyncio
import json
import logging

import httpx
import pytest
from conftest import School

from app.refine import join_tokens
from app.refine_schemas import Token

SECRET = "I wud mak a card"


def token(text, original=None, edit_types=(), confidence=0.9):
    return {
        "text": text,
        "original": original,
        "alternatives": [],
        "confidence": confidence,
        "edit_types": list(edit_types),
        "accepted": None,
    }


RULE = {
    "original_text": SECRET,
    "tokens": [token("I"), token("wud"), token("make", "mak", ["MISSING_LETTER"]), token("a"), token("card")],
    "corrected_text": "I wud make a card",
    "source": "rules",
}
INPUT = {"lines": [{"line_index": 0, "candidates": [SECRET], "words": []}], "language": "en", "child_age": 8}
GOOD = {
    "original_text": "ignored",
    "tokens": [
        token("I"),
        token("would", "wud", ["PHONETIC"]),
        token("make", "mak", ["MISSING_LETTER"]),
        token("a"),
        token("card"),
        token("."),
    ],
    "corrected_text": "ignored",
    "source": "rules+llm",
}


def groq_reply(content):
    return httpx.Response(200, json={"choices": [{"message": {"content": content}}]})


@pytest.fixture
def run(make_client):
    """Call /api/intent/refine with a mocked Groq; returns (response, requests sent to Groq)."""

    def call(handler=None, api_key="gsk-test", body=None, **settings):
        client = make_client(groq_api_key=api_key, **settings)
        seen = []

        async def transport_handler(request):
            seen.append(request)
            result = handler(request)
            return await result if asyncio.iscoroutine(result) else result

        client.app.state.groq_transport = httpx.MockTransport(transport_handler)
        school = School(client)
        headers = school.auth(school.child()["child_token"])
        body = body or {"engine_input": INPUT, "rule_correction": RULE}
        return client.post("/api/intent/refine", json=body, headers=headers), seen

    return call


def test_uses_llm_correction(run):
    response, seen = run(lambda _: groq_reply(json.dumps(GOOD)))
    result = response.json()
    assert result["source"] == "rules+llm"
    assert result["original_text"] == SECRET
    assert result["corrected_text"] == "I would make a card."
    assert result["tokens"][1]["original"] == "wud"
    assert result["tokens"][1]["edit_types"] == ["PHONETIC"]
    sent = json.loads(seen[0].content)
    assert sent["temperature"] == 0.1 and sent["response_format"] == {"type": "json_object"}
    assert sent["model"] == "openai/gpt-oss-20b" and sent["reasoning_effort"] == "low"
    assert "dyslexic child aged 6 to 12" in sent["messages"][0]["content"]
    assert seen[0].headers["authorization"] == "Bearer gsk-test"


def test_camel_case_app_gets_camel_case_back(run):
    camel_rule = {
        "originalText": SECRET,
        "tokens": [
            {"text": t["text"], "original": t["original"], "confidence": 1, "editTypes": t["edit_types"]}
            for t in RULE["tokens"]
        ],
        "correctedText": "I wud make a card",
        "source": "rules",
    }
    camel_input = {"lines": [{"lineIndex": 0, "candidates": [SECRET]}], "childAge": 8}
    body = {"engine_input": camel_input, "rule_correction": camel_rule}
    result = run(lambda _: groq_reply(json.dumps(GOOD)), body=body)[0].json()
    assert result["correctedText"] == "I would make a card."
    assert result["tokens"][1]["editTypes"] == ["PHONETIC"] and "edit_types" not in result["tokens"][1]
    fallback = run(lambda _: httpx.Response(500), body=body)[0].json()
    assert fallback == camel_rule


def assert_fallback(response):
    assert response.status_code == 200
    assert response.json() == RULE


def test_missing_key_never_calls_groq(run):
    response, seen = run(lambda _: groq_reply(json.dumps(GOOD)), api_key=None)
    assert_fallback(response)
    assert seen == []


def _with_tokens(tokens):
    return json.dumps({**GOOD, "tokens": tokens})


@pytest.mark.parametrize(
    "handler",
    [
        lambda _: httpx.Response(500),
        lambda _: httpx.Response(429),
        lambda _: httpx.Response(200, json={"unexpected": True}),
        lambda _: groq_reply("not json"),
        lambda _: groq_reply('{"tokens": []}'),
        # unknown edit type
        lambda _: groq_reply(_with_tokens([token("I", "I", ["MAGIC"])])),
        # adds an idea
        lambda _: groq_reply(_with_tokens(GOOD["tokens"] + [token("birthday", None, ["MISSING_WORD"])])),
        # drops the child's words
        lambda _: groq_reply(_with_tokens(GOOD["tokens"][:3])),
        # claims an invented word is unchanged
        lambda _: groq_reply(_with_tokens(GOOD["tokens"] + [token("today")])),
        # swaps in an unrelated word
        lambda _: groq_reply(_with_tokens(GOOD["tokens"][:4] + [token("zoo", "card", ["OTHER"])])),
        # changes a word without saying how
        lambda _: groq_reply(_with_tokens([token("I"), token("would", "wud")] + GOOD["tokens"][2:])),
    ],
)
def test_bad_replies_fall_back(run, handler):
    assert_fallback(run(handler)[0])


def test_network_error_falls_back(run):
    def handler(request):
        raise httpx.ConnectError("boom", request=request)

    assert_fallback(run(handler)[0])


def test_timeout_falls_back(run):
    async def slow(_request):
        await asyncio.sleep(2)
        return groq_reply(json.dumps(GOOD))

    assert_fallback(run(lambda r: slow(r), groq_timeout=0.05)[0])


def test_default_timeout_is_8_seconds(client):
    assert client.app.state.settings.groq_timeout == 8


def test_child_text_is_never_logged(run, caplog):
    caplog.set_level(logging.DEBUG)
    run(lambda _: groq_reply(SECRET))
    run(lambda _: groq_reply(_with_tokens([token(SECRET)])))
    run(lambda _: httpx.Response(400, text=SECRET))
    assert "refine fallback" in caplog.text
    assert "wud" not in caplog.text


def test_merged_and_split_words(run):
    rule = {
        "original_text": "a tor nado\nplayingon",
        "tokens": [
            token("a"),
            token("tornado", "tor nado", ["JOINED_SPLIT_WORD"]),
            token("playing", "playingon", ["SPLIT_MERGED_WORDS"]),
            token("on", "playingon", ["SPLIT_MERGED_WORDS"]),
        ],
        "corrected_text": "a tornado playing on",
        "source": "rules",
    }
    body = {"engine_input": INPUT, "rule_correction": rule}
    result = run(lambda _: groq_reply(json.dumps(rule | {"source": "rules+llm"})), body=body)[0].json()
    assert result["source"] == "rules+llm" and result["corrected_text"] == "a tornado playing on"


def test_rate_limited_calls_fall_back(run):
    response, seen = run(lambda _: groq_reply(json.dumps(GOOD)), refine_limit_per_child=0)
    assert_fallback(response)
    assert seen == []


def test_only_children_may_refine(client, school):
    body = {"engine_input": INPUT, "rule_correction": RULE}
    assert client.post("/api/intent/refine", json=body).status_code == 401
    teacher = school.auth(school.teacher()["teacher_token"])
    assert client.post("/api/intent/refine", json=body, headers=teacher).status_code == 403


def test_invalid_body_does_not_echo_text(run):
    body = {"engine_input": INPUT, "rule_correction": {"original_text": SECRET}}
    response, _ = run(lambda _: groq_reply("x"), body=body)
    assert response.status_code == 422 and "wud" not in response.text


def test_join_tokens():
    words = ["He", "said", '"', "no", ",", "thanks", '"', "(", "twice", ")", "!"]
    assert join_tokens([Token(text=w, confidence=1) for w in words]) == 'He said "no, thanks" (twice)!'
