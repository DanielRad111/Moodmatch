from fastapi import FastAPI, File, UploadFile, HTTPException
from fastapi.middleware.cors import CORSMiddleware
import tensorflow as tf
import numpy as np
from PIL import Image
import io
import cv2
import os

app = FastAPI(title="Emotion Recognition API")

# Enable CORS — origins are configurable via ALLOWED_ORIGINS env var
_raw_origins = os.getenv("ALLOWED_ORIGINS", "http://localhost:3000")
allowed_origins = [o.strip() for o in _raw_origins.split(",") if o.strip()]

app.add_middleware(
    CORSMiddleware,
    allow_origins=allowed_origins,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Load the emotion classification model and Haar cascade face detector
model = tf.keras.models.load_model('app/emotion_model_v3.h5')
face_cascade = cv2.CascadeClassifier(cv2.data.haarcascades + 'haarcascade_frontalface_default.xml')
EMOTION_LABELS = ['angry', 'disgust', 'fear', 'happy', 'neutral', 'sad', 'surprise']

def detect_and_extract_face(image: Image.Image) -> np.ndarray:
    """Detect and extract the face from the provided image"""
    # Convert PIL Image to OpenCV format
    img_cv = cv2.cvtColor(np.array(image), cv2.COLOR_RGB2BGR)
    gray = cv2.cvtColor(img_cv, cv2.COLOR_BGR2GRAY)
    
    # Detect faces using Haar cascade
    faces = face_cascade.detectMultiScale(
        gray,
        scaleFactor=1.1,
        minNeighbors=5,
        minSize=(30, 30)
    )
    
    if len(faces) == 0:
        raise HTTPException(status_code=400, detail="No face detected in image")
    
    # Extract the first detected face
    (x, y, w, h) = faces[0]
    face_roi = gray[y:y+h, x:x+w]
    
    # Resize to 48x48 to match model input dimensions
    face_resized = cv2.resize(face_roi, (48, 48))
    
    # Normalize pixel values and reshape for inference
    face_normalized = face_resized / 255.0
    face_array = face_normalized.reshape(1, 48, 48, 1)
    
    return face_array

@app.get("/")
def root():
    return {"message": "Emotion Recognition API", "status": "running"}

@app.post("/predict")
async def predict_emotion(file: UploadFile = File(...)):
    """Endpoint for emotion prediction with built-in face detection"""
    try:
        # Read image contents
        contents = await file.read()
        image = Image.open(io.BytesIO(contents))
        
        # Detect and extract face from image
        try:
            face_array = detect_and_extract_face(image)
        except HTTPException as e:
            return {
                "error": "no_face_detected",
                "message": "No face detected in the image. Please ensure your face is clearly visible.",
                "emotion": None,
                "confidence": 0.0
            }
        
        # Perform inference on the extracted face
        predictions = model.predict(face_array, verbose=0)[0]
        
        # Construct response containing all class probabilities
        result = {
            "emotion": EMOTION_LABELS[np.argmax(predictions)],
            "confidence": float(np.max(predictions)),
            "all_predictions": {
                emotion: float(prob) 
                for emotion, prob in zip(EMOTION_LABELS, predictions)
            },
            "face_detected": True
        }
        
        return result
    
    except Exception as e:
        return {"error": str(e), "face_detected": False}, 500

@app.get("/health")
def health_check():
    return {"status": "healthy", "model_loaded": model is not None}

if __name__ == "__main__":
    import uvicorn
    uvicorn.run(app, host="0.0.0.0", port=8000)
