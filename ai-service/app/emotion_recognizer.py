import cv2
import numpy as np
import tensorflow as tf
from tensorflow.keras.models import load_model
import os
import argparse
from mtcnn import MTCNN

class FaceEmotionRecognizer:
    """
    A class to perform real-time facial emotion recognition using a pre-trained CNN model.
    """
    
    EMOTION_LABELS = ['Angry', 'Disgust', 'Fear', 'Happy', 'Neutral', 'Sad', 'Surprise']

    def __init__(self, model_path='emotion_model_v3.h5'):
        """
        Initialize the recognizer by loading the model and face cascade classifier.
        
        Args:
            model_path (str): Path to the trained Keras model file.
        """
        self.model_path = model_path
        self.model = self._load_model()
        self.face_detector = MTCNN()

    def _load_model(self):
        """
        Load the trained emotion recognition model.
        """
        if not os.path.exists(self.model_path):
            raise FileNotFoundError(f"Model file not found at: {self.model_path}")
        
        print(f"Loading model from {self.model_path}...")
        try:
            model = load_model(self.model_path)
            print("Model loaded successfully!")
            return model
        except Exception as e:
            raise RuntimeError(f"Failed to load model: {e}")

    def detect_faces(self, rgb_image):
        """
        Detect faces using MTCNN.
        Returns a list of clean bounding boxes (x, y, w, h).
        """
        faces = self.face_detector.detect_faces(rgb_image)
        boxes = []
        for face in faces:
            x, y, w, h = face['box']
            # MTCNN can sometimes return negative coordinates at edges
            x, y = max(0, x), max(0, y)
            boxes.append((x, y, w, h))
        return boxes

    def predict_emotion(self, face_image):
        """
        Predict the emotion from a cropped face image.

        Args:
            face_image (numpy.ndarray): Cropped face image.

        Returns:
            tuple: (predicted_emotion_label, confidence_score)
        """
        # 1. Resize to 48x48 (model input size)
        roi_gray = cv2.resize(face_image, (48, 48))
        # 2. Normalize pixel values
        roi_pixels = roi_gray.astype('float32') / 255.0
        # 3. Reshape for the model (1, 48, 48, 1)
        roi_pixels = np.expand_dims(roi_pixels, axis=0)
        roi_pixels = np.expand_dims(roi_pixels, axis=-1)

        # 4. Make prediction
        prediction = self.model.predict(roi_pixels, verbose=0)
        max_index = int(np.argmax(prediction))
        predicted_emotion = self.EMOTION_LABELS[max_index]
        confidence = prediction[0][max_index] * 100
        
        return predicted_emotion, confidence

    def run(self):
        """
        Start the webcam feed and perform real-time emotion recognition.
        """
        cap = cv2.VideoCapture(0)

        if not cap.isOpened():
            print("Error: Could not open webcam.")
            return

        print("Starting video stream. Press 'q' to quit.")

        while True:
            ret, frame = cap.read()
            if not ret:
                break
            
            rgb_frame = cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)
            gray_frame = cv2.cvtColor(frame, cv2.COLOR_BGR2GRAY)
            
            # Use MTCNN on RGB to get bounding boxes
            faces = self.detect_faces(rgb_frame)

            for (x, y, w, h) in faces:
                # Extract face region of interest (ROI)
                roi_gray = gray_frame[y:y+h, x:x+w]
                
                try:
                    emotion, confidence = self.predict_emotion(roi_gray)
                    
                    # Draw bounding box and label
                    color = (0, 255, 0) # Green
                    cv2.rectangle(frame, (x, y), (x+w, y+h), color, 2)
                    text = f"{emotion} ({confidence:.1f}%)"
                    cv2.putText(frame, text, (x, y-10), cv2.FONT_HERSHEY_SIMPLEX, 0.9, color, 2)
                except Exception as e:
                    print(f"Prediction error: {e}")
                    continue

            cv2.imshow('Emotion Recognition Demo', frame)

            # Quit on 'q' key press
            if cv2.waitKey(1) & 0xFF == ord('q'):
                break

        cap.release()
        cv2.destroyAllWindows()

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Real-time Facial Emotion Recognition")
    parser.add_argument("--model", type=str, default="emotion_model_v1.h5", help="Path to the trained model file")
    
    args = parser.parse_args()
    
    try:
        if not os.path.exists(args.model):
             # basic fallback for running from parent directory
             if os.path.exists(os.path.join("app", args.model)):
                 args.model = os.path.join("app", args.model)

        recognizer = FaceEmotionRecognizer(model_path=args.model)
        recognizer.run()
    except Exception as e:
        print(f"Application Error: {e}")