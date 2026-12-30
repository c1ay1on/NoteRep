import json
import os
from dataclasses import replace

import pytest
from fastapi.testclient import TestClient

from app.config import Settings
from app.db import Base, make_engine
from app.main import create_app

PDF = b"%PDF-1.4\n%test\n"
PDF_FIELDS = ("clean_pdf", "transcript_child_pdf", "transcript_adult_pdf")
SUMMARY = {"counts": {"REVERSAL": 2, "PHONETIC": 1}, "low_confidence_words": ["pig"], "word_count": 12}


@pytest.fixture
def settings(tmp_path):
    # Set TEST_DATABASE_URL to run the whole suite against Postgres.
    url = os.getenv("TEST_DATABASE_URL")
    if url:
        engine = make_engine(url)
        Base.metadata.drop_all(engine)
        engine.dispose()
    return Settings(database_url=url or f"sqlite:///{tmp_path}/test.db", secret_key="test-secret")


@pytest.fixture
def make_client(settings):
    clients = []

    def make(**overrides):
        client = TestClient(create_app(replace(settings, **overrides)))
        client.__enter__()
        clients.append(client)
        return client

    yield make
    for client in clients:
        client.__exit__(None, None, None)


@pytest.fixture
def client(make_client):
    return make_client()


class School:
    """Shortcuts for setting up teachers, classes, families and works."""

    def __init__(self, client):
        self.client = client

    @staticmethod
    def auth(token):
        return {"Authorization": f"Bearer {token}"}

    def teacher(self, name="Ms Rao", pin="2468"):
        response = self.client.post("/api/teachers", json={"name": name, "pin": pin})
        assert response.status_code == 200, response.text
        return response.json()

    def school_class(self, token, name="3B"):
        response = self.client.post("/api/classes", json={"name": name}, headers=self.auth(token))
        assert response.status_code == 200, response.text
        return response.json()

    def child(self, class_code=None, first_name="Asha", age=8):
        body = {"first_name": first_name, "age": age}
        if class_code:
            body["class_code"] = class_code
        response = self.client.post("/api/children/join", json=body)
        assert response.status_code == 200, response.text
        return response.json()

    def parent(self, family_code):
        response = self.client.post("/api/parents/join", json={"family_code": family_code})
        assert response.status_code == 200, response.text
        return response.json()

    def upload(self, token, meta=None, summary=None, files=None):
        data = {
            "meta": json.dumps(meta if meta is not None else {"title": "My card"}),
            "summary": json.dumps(summary if summary is not None else SUMMARY),
        }
        if files is None:
            files = {kind: (f"{kind}.pdf", PDF + kind.encode(), "application/pdf") for kind in PDF_FIELDS}
        return self.client.post("/api/works", data=data, files=files, headers=self.auth(token))


@pytest.fixture
def school(client):
    return School(client)
