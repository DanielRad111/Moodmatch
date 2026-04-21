# AI Service - Facial Emotion Recognition

## Overview
This project implements a **Real-time Facial Emotion Recognition** system using Deep Learning. It utilizes a custom Convolutional Neural Network (CNN) trained on the **FER-2013** dataset to classify faces into 7 emotion categories:
*   Angry
*   Disgust
*   Fear
*   Happy
*   Neutral
*   Sad
*   Surprise

The system provides a real-time webcam inference script and (upcoming) a RESTful API for integration.

## Features
*   **Deep Learning Model**: Custom CNN architecture built with TensorFlow/Keras.
*   **Real-time Inference**: OpenCV integration for distinct emotion detection via webcam.
*   **Extensible API**: FastAPI backend for model serving (in progress).

## Tech Stack
*   **Python 3.9+**
*   **TensorFlow/Keras**: Model training and inference.
*   **OpenCV**: Image processing and real-time video capture.
*   **FastAPI**: Backend API framework.
*   **NumPy & Pandas**: Data manipulation.

## Installation

1.  **Clone the repository:**
    ```bash
    git clone https://github.com/DanielRad111/Facial-Emotion-Recognition-Using-Deep-Learning.git
    cd ai-service
    ```

2.  **Create a virtual environment:**
    ```bash
    python -m venv venv
    source venv/bin/activate  # On Windows: venv\Scripts\activate
    ```

3.  **Install dependencies:**
    ```bash
    pip install -r requirements.txt
    ```

## Usage

### 1. Run Real-time Demo
To start the webcam emotion detector:
```bash
python app/emotion_recognizer.py
```
Press `q` to quit the application.

### 2. Train the Model (Optional)
The model is already trained and saved as `emotion_model_v1.h5`. To retrain:
1.  Ensure the FER-2013 dataset is in `data/`.
2.  Run the notebook `app/notebook.ipynb`.

### 3. Start the API (Coming Soon)
```bash
uvicorn app.main:app --reload
```

## Project Structure
```
ai-service/
├── app/
│   ├── emotion_recognizer.py          # Real-time inference script
│   ├── main.py          # FastAPI application (WIP)
│   ├── notebook.ipynb   # Model training notebook
│   └── emotion_model.h5 # Trained model artifact
├── data/                # Dataset directory
├── requirements.txt     # Project dependencies
└── README.md            # Project documentation
```
