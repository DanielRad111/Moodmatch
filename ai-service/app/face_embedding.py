"""
face_embedding.py
-----------------
FastAPI router for the /extract-face endpoint.
Uses InsightFace (buffalo_l / ArcFace) to extract a 512-dimensional embedding
from the largest detected face in a Base64-encoded image.
"""

import base64
import io
import logging
from typing import List

import cv2
import numpy as np
from fastapi import APIRouter, HTTPException
from insightface.app import FaceAnalysis
from pydantic import BaseModel

logger = logging.getLogger(__name__)

router = APIRouter()

# ---------------------------------------------------------------------------
# Model initialisation (loaded once at module import time so the first
# request is not penalised by a cold-start).
# ---------------------------------------------------------------------------
_face_app: FaceAnalysis | None = None


def _get_face_app() -> FaceAnalysis:
    global _face_app
    if _face_app is None:
        # buffalo_l bundles detection (RetinaFace) + recognition (ArcFace-512)
        _face_app = FaceAnalysis(
            name="buffalo_l",
            allowed_modules=["detection", "recognition"],
        )
        # ctx_id=-1 → CPU; use 0 for the first CUDA GPU
        _face_app.prepare(ctx_id=-1, det_size=(640, 640))
        logger.info("InsightFace buffalo_l model loaded successfully.")
    return _face_app


# ---------------------------------------------------------------------------
# Pydantic schemas
# ---------------------------------------------------------------------------
class FaceEmbeddingRequest(BaseModel):
    """Payload sent by the Spring Boot backend."""

    image_base64: str  # pure Base64 string (no data-URI prefix required)


class FaceEmbeddingResponse(BaseModel):
    """Returns the 512-d float list."""

    embedding: List[float]
    face_count: int


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------
def _decode_base64_image(b64_string: str) -> np.ndarray:
    """Convert a Base64 string to an OpenCV BGR ndarray."""
    # Strip optional data-URI prefix  (e.g. "data:image/jpeg;base64,...")
    if "," in b64_string:
        b64_string = b64_string.split(",", 1)[1]

    try:
        image_bytes = base64.b64decode(b64_string)
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Invalid Base64 data: {exc}")

    nparr = np.frombuffer(image_bytes, np.uint8)
    image = cv2.imdecode(nparr, cv2.IMREAD_COLOR)

    if image is None:
        raise HTTPException(status_code=400, detail="Could not decode image bytes into a valid image.")

    return image


def _largest_face(faces):
    """Return the face with the biggest bounding-box area."""
    return max(faces, key=lambda f: (f.bbox[2] - f.bbox[0]) * (f.bbox[3] - f.bbox[1]))


# ---------------------------------------------------------------------------
# Endpoint
# ---------------------------------------------------------------------------
@router.post("/extract-face", response_model=FaceEmbeddingResponse)
async def extract_face(payload: FaceEmbeddingRequest):
    """
    Accepts a JSON body ``{"image_base64": "<b64>"}`` and returns the
    512-dimensional ArcFace embedding of the largest detected face.
    """
    face_app = _get_face_app()

    # 1. Decode image
    bgr_image = _decode_base64_image(payload.image_base64)

    # InsightFace expects RGB
    rgb_image = cv2.cvtColor(bgr_image, cv2.COLOR_BGR2RGB)

    # 2. Detect faces + extract embeddings in one pass
    faces = face_app.get(rgb_image)

    if not faces:
        raise HTTPException(status_code=422, detail="No face detected in the provided image.")

    # 3. Pick largest face and return its embedding
    face = _largest_face(faces)

    if face.embedding is None:
        raise HTTPException(status_code=422, detail="Face detected but embedding extraction failed.")

    # Explicitly calculate L2-normalized unit vector to guarantee distances are bounded [0, 2]
    raw_embedding = face.embedding
    norm = np.linalg.norm(raw_embedding)
    if norm == 0:
        raise HTTPException(status_code=422, detail="Face embedding has zero norm.")
        
    normalized_embedding = raw_embedding / norm
    embedding: List[float] = normalized_embedding.tolist()

    return FaceEmbeddingResponse(embedding=embedding, face_count=len(faces))
