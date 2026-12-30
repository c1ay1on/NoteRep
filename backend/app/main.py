"""Application factory. Run with: uvicorn app.main:app"""
import logging
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, RedirectResponse
from fastapi.staticfiles import StaticFiles
from sqlalchemy.exc import SQLAlchemyError
from sqlalchemy.orm import sessionmaker
from starlette.middleware.sessions import SessionMiddleware

from . import dashboard
from .config import Settings
from .db import Base, make_engine
from .middleware import BodyLimitMiddleware
from .ratelimit import RateLimiter
from .routers import accounts, intent, works


logger = logging.getLogger("noterep")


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
    app.include_router(dashboard.router)
    app.mount("/static", StaticFiles(directory=Path(__file__).parent / "static"), name="static")

    @app.exception_handler(dashboard.LoginNeeded)
    def login_needed(_request, _error):
        return RedirectResponse("/teacher", status_code=303)

    @app.exception_handler(RequestValidationError)
    def invalid_request(_request, error: RequestValidationError):
        # The default reply echoes the input, which may be a child's writing.
        problems = [{"loc": e["loc"], "msg": e["msg"], "type": e["type"]} for e in error.errors()]
        return JSONResponse({"detail": problems}, 422)

    @app.exception_handler(SQLAlchemyError)
    def database_error(_request, error: SQLAlchemyError):
        # Database messages can quote stored text, so log only the error type.
        logger.error("database error: %s", type(getattr(error, "orig", None) or error).__name__)
        return JSONResponse({"detail": "Database error"}, 500)

    app.add_middleware(
        SessionMiddleware,
        secret_key=settings.secret_key,
        session_cookie="noterep_teacher",
        max_age=12 * 60 * 60,
        same_site="lax",
        https_only=settings.cookie_secure,
    )
    app.add_middleware(BodyLimitMiddleware, max_pdf_bytes=settings.max_pdf_bytes)
    return app


app = create_app()
