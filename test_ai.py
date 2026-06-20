import requests
import numpy as np

# Create a dummy image
img = np.zeros((480, 640, 3), dtype=np.uint8)
import cv2
import base64

_, buffer = cv2.imencode('.jpg', img)
b64 = base64.b64encode(buffer).decode('utf-8')

try:
    resp = requests.post("http://localhost:3850/extract-face", json={"image_base64": b64})
    print(resp.status_code, resp.text)
except Exception as e:
    print(e)
