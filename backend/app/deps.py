"""Request dependencies: database session, bearer auth and access rules."""
from collections.abc import Iterator
from dataclasses import dataclass

from fastapi import Depends, HTTPException, Request
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy import select
from sqlalchemy.orm import Session

from .models import Child, Parent, SchoolClass, Teacher, Work


def get_db(request: Request) -> Iterator[Session]:
    with request.app.state.session_factory() as db:
        yield db


def client_ip(request: Request) -> str:
    return request.client.host if request.client else "unknown"


def limit_joins(request: Request) -> None:
    state = request.app.state
    # The total cap still holds if someone spoofs their address.
    if not (
        state.limiter.allow(f"join:{client_ip(request)}", state.settings.join_limit_per_ip)
        and state.limiter.allow("join:*", state.settings.join_limit_total)
    ):
        raise HTTPException(429, "Too many attempts. Wait a minute and try again.", {"Retry-After": "60"})


@dataclass
class Principal:
    role: str  # "teacher", "child" or "parent"
    user: Teacher | Child | Parent


bearer = HTTPBearer(auto_error=False)


def unauthorized() -> HTTPException:
    return HTTPException(401, "Missing or invalid token", {"WWW-Authenticate": "Bearer"})


def get_principal(
    credentials: HTTPAuthorizationCredentials | None = Depends(bearer),
    db: Session = Depends(get_db),
) -> Principal:
    if credentials is None:
        raise unauthorized()
    for role, model in (("child", Child), ("parent", Parent), ("teacher", Teacher)):
        user = db.scalar(select(model).where(model.token == credentials.credentials))
        if user is not None:
            # Release the connection now: uploads and Groq calls can take many seconds.
            db.commit()
            return Principal(role, user)
    raise unauthorized()


def require(role: str):
    def dependency(principal: Principal = Depends(get_principal)):
        if principal.role != role:
            raise HTTPException(403, f"This needs a {role} token")
        return principal.user

    return dependency


def teacher_has_child(db: Session, teacher_id: str, child: Child) -> bool:
    if child.class_id is None:
        return False
    school_class = db.get(SchoolClass, child.class_id)
    return school_class is not None and school_class.teacher_id == teacher_id


def readable_child(db: Session, principal: Principal, child_id: str) -> Child:
    """Return the child if this principal may read them, else 404 (hides existence)."""
    child = db.get(Child, child_id)
    if child is not None:
        if principal.role == "child" and principal.user.id == child.id:
            return child
        if principal.role == "parent" and principal.user.child_id == child.id:
            return child
        if principal.role == "teacher" and teacher_has_child(db, principal.user.id, child):
            return child
    raise HTTPException(404, "Not found")


def readable_work(db: Session, principal: Principal, work_id: str) -> Work:
    work = db.get(Work, work_id)
    if work is None:
        raise HTTPException(404, "Not found")
    readable_child(db, principal, work.child_id)
    return work
