"""Application factory. Run with: uvicorn app.main:app"""
from contextlib import asynccontextmanager

from fastapi import FastAPI
from sqlalchemy.orm import sessionmaker

from .config import Settings
from .db import Base, make_engine
from .middleware import BodyLimitMiddleware
from .ratelimit import RateLimiter
from .routers import accounts, intent, works


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or Settings.from_env()
    engine = make_engine(settings.database_url)

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        Base.metadata.create_all(engine)
        yield
        engine.dispose()

    app = FastAPI(title="NoteRep API", lifespan=lifespan)
    app.state.settings = settings
    app.state.session_factory = sessionmaker(engine, expire_on_commit=False)
    app.state.limiter = RateLimiter()
    app.state.groq_transport = None  # tests replace this with a mock

    @app.get("/health")
    def health():
        return {"status": "ok"}

    app.include_router(accounts.router)
    app.include_router(works.router)
    app.include_router(intent.router)
    app.add_middleware(BodyLimitMiddleware, max_pdf_bytes=settings.max_pdf_bytes)
    return app


app = create_app()
