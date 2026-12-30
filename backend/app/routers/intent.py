"""POST /api/intent/refine."""
from fastapi import APIRouter, Body, Depends, HTTPException, Request
from pydantic import ValidationError

from ..clean import is_clean
from ..deps import require
from ..models import Child
from ..refine import refine
from ..refine_schemas import Correction, EngineInput

router = APIRouter(prefix="/api/intent")


@router.post("/refine")
async def refine_intent(
    request: Request,
    body: dict = Body(...),
    child: Child = Depends(require("child")),
):
    if not is_clean(body):
        raise HTTPException(422, "Body contains characters or numbers that cannot be stored")
    raw_input, raw_rule = body.get("engine_input"), body.get("rule_correction")
    try:
        engine_input = EngineInput.model_validate(raw_input)
        rule = Correction.model_validate(raw_rule)
    except ValidationError as error:
        # Say which fields are wrong without echoing their contents.
        fields = [".".join(map(str, e["loc"])) for e in error.errors()][:10]
        raise HTTPException(422, {"invalid_fields": fields}) from None

    state = request.app.state
    result = None
    if state.limiter.allow(f"refine:{child.id}", state.settings.refine_limit_per_child):
        result = await refine(state.settings, engine_input, rule, state.groq_transport)
    if result is None:
        return {**raw_rule, "source": "rules"}
    # Answer in the key style the app used: snake_case, or Kotlin's camelCase.
    camel = "originalText" in raw_rule
    return result.model_dump(mode="json", by_alias=camel)
