"""Cap request bodies so oversized uploads are cut off while still arriving."""
from fastapi import HTTPException
from starlette.responses import JSONResponse

from .config import MB


class BodyLimitMiddleware:
    def __init__(self, app, max_pdf_bytes: int):
        self.app = app
        # Three PDFs, the meta and summary parts, and multipart overhead.
        self.upload_limit = 3 * max_pdf_bytes + 3 * MB

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        if "\x00" in scope["path"] or b"%00" in scope["query_string"]:
            response = JSONResponse({"detail": "Bad request"}, 400)
            return await response(scope, receive, send)
        limit = self.upload_limit if scope["path"].rstrip("/") == "/api/works" else MB
        length = dict(scope["headers"]).get(b"content-length", b"0")
        if length.isdigit() and int(length) > limit:
            response = JSONResponse({"detail": "Request body too large"}, 413)
            return await response(scope, receive, send)

        received = 0

        async def limited_receive():
            nonlocal received
            message = await receive()
            received += len(message.get("body", b""))
            if received > limit:
                raise HTTPException(413, "Request body too large")
            return message

        await self.app(scope, limited_receive, send)
