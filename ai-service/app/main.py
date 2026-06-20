from fastapi import FastAPI, File, UploadFile, HTTPException
from fastapi.middleware.cors import CORSMiddleware
import cv2
import numpy as np
import io
from app.emotion_recognizer import FaceEmotionRecognizer
from app.face_embedding import router as face_embedding_router
import os

app = FastAPI(
    title="Facial Emotion Recognition API",
    description="API for detecting emotions from facial images using a custom CNN.",
    version="1.0.0"
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],  # tighten this in production
    allow_methods=["*"],
    allow_headers=["*"],
)

# Face-embedding router (InsightFace / ArcFace)
app.include_router(face_embedding_router)

# Global recognizer instance
recognizer = None

@app.on_event("startup")
async def startup_event():
    """ Load the model on startup """
    global recognizer

    # Try candidate model paths in order of preference
    candidates = [
        os.path.join("app", "emotion_model_final.h5"),
        os.path.join("app", "emotion_model_v6_best.h5"),
        "emotion_model_final.h5",
        "emotion_model_v6_best.h5",
    ]
    model_path = next((p for p in candidates if os.path.exists(p)), None)

    if model_path is None:
        print("WARNING: No model file found. Prediction endpoint will be unavailable.")
        return

    try:
        recognizer = FaceEmotionRecognizer(model_path=model_path)
        print(f"Model loaded from {model_path}")
    except Exception as e:
        print(f"Failed to load model: {e}")

@app.get("/")
def read_root():
    return {"message": "Welcome to the Facial Emotion Recognition API. Use /predict to analyze images."}

@app.post("/predict")
async def predict_emotion(file: UploadFile = File(...)):
    """
    Detect faces and predict emotion from an uploaded image file.
    """
    if not recognizer:
        raise HTTPException(status_code=503, detail="Model not loaded")

    # Read image content
    contents = await file.read()
    nparr = np.frombuffer(contents, np.uint8)
    image = cv2.imdecode(nparr, cv2.IMREAD_COLOR)

    if image is None:
        raise HTTPException(status_code=400, detail="Invalid image file")

    # Convert to RGB for MTCNN detection, and Gray for emotion processing
    rgb_image = cv2.cvtColor(image, cv2.COLOR_BGR2RGB)
    gray_image = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    
    # Detect faces using the new MTCNN wrapper
    faces = recognizer.detect_faces(rgb_image)

    if len(faces) == 0:
        return {"message": "No faces detected", "predictions": []}

    results = []
    for (x, y, w, h) in faces:
        roi_gray = gray_image[y:y+h, x:x+w]
        try:
            emotion, confidence = recognizer.predict_emotion(roi_gray)
            results.append({
                "emotion": emotion,
                "confidence": float(confidence),
                "box": {"x": int(x), "y": int(y), "w": int(w), "h": int(h)}
            })
        except Exception as e:
            print(f"Error processing face: {e}")
            continue

    return {"message": f"Detected {len(results)} faces", "predictions": results}
