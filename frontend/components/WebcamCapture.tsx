'use client';

import { useRef, useState, useCallback, useEffect } from 'react';

interface EmotionPrediction {
  emotion: string | null;
  confidence: number;
  all_predictions: Record<string, number>;
  face_detected?: boolean;
  error?: string;
  message?: string;
}

const API_URL = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8000';

export default function WebcamCapture() {
  const videoRef = useRef<HTMLVideoElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [isStreaming, setIsStreaming] = useState(false);
  const [prediction, setPrediction] = useState<EmotionPrediction | null>(null);
  const [isProcessing, setIsProcessing] = useState(false);
  const intervalRef = useRef<NodeJS.Timeout | null>(null);

  const startWebcam = async () => {
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { width: 640, height: 480 }
      });

      if (videoRef.current) {
        videoRef.current.srcObject = stream;
        setIsStreaming(true);

        intervalRef.current = setInterval(() => {
          captureAndPredict();
        }, 500);
      }
    } catch (err) {
      console.error('Error accessing webcam:', err);
      alert('Nu pot accesa camera! Verifică permisiunile.');
    }
  };

  const stopWebcam = () => {
    if (videoRef.current && videoRef.current.srcObject) {
      const stream = videoRef.current.srcObject as MediaStream;
      stream.getTracks().forEach(track => track.stop());
      setIsStreaming(false);
      setPrediction(null);

      if (intervalRef.current) {
        clearInterval(intervalRef.current);
        intervalRef.current = null;
      }
    }
  };

  const captureAndPredict = useCallback(async () => {
    if (!videoRef.current || !canvasRef.current || isProcessing) return;

    setIsProcessing(true);
    const canvas = canvasRef.current;
    const video = videoRef.current;

    canvas.width = video.videoWidth;
    canvas.height = video.videoHeight;
    const ctx = canvas.getContext('2d');

    if (ctx) {
      ctx.drawImage(video, 0, 0);

      canvas.toBlob(async (blob) => {
        if (!blob) return;

        const formData = new FormData();
        formData.append('file', blob, 'frame.jpg');

        try {
          const response = await fetch(`${API_URL}/predict`, {
            method: 'POST',
            body: formData,
          });

          if (response.ok) {
            const data = await response.json();
            // AI service returns: { message, predictions: [{emotion, confidence, box}] }
            // confidence is 0-100, emotion is capitalized (e.g. "Happy")
            if (data.predictions && data.predictions.length > 0) {
              const top = data.predictions[0];
              setPrediction({
                emotion: top.emotion.toLowerCase(),
                confidence: top.confidence / 100, // normalize to 0-1
                all_predictions: {},              // not returned by API; empty for now
                face_detected: true,
              });
            } else {
              // no face detected
              setPrediction({
                emotion: null,
                confidence: 0,
                all_predictions: {},
                error: 'no_face_detected',
              });
            }
          }
        } catch (error) {
          console.error('Prediction error:', error);
        } finally {
          setIsProcessing(false);
        }
      }, 'image/jpeg', 0.8);
    }
  }, [isProcessing]);

  useEffect(() => {
    return () => {
      if (intervalRef.current) {
        clearInterval(intervalRef.current);
      }
    };
  }, []);

  const getEmotionEmoji = (emotion: string) => {
    const emojis: Record<string, string> = {
      happy: '😊',
      sad: '😢',
      angry: '😠',
      surprise: '😲',
      fear: '😨',
      disgust: '🤢',
      neutral: '😐'
    };
    return emojis[emotion] || '😐';
  };

  const getEmotionColor = (emotion: string) => {
    const colors: Record<string, string> = {
      happy: 'text-green-500',
      sad: 'text-blue-500',
      angry: 'text-red-500',
      surprise: 'text-yellow-500',
      fear: 'text-purple-500',
      disgust: 'text-orange-500',
      neutral: 'text-gray-500'
    };
    return colors[emotion] || 'text-gray-500';
  };

  return (
    <div className="flex flex-col items-center gap-6 p-8">
      <h1 className="text-4xl font-bold gradient-text">
        Emotion Recognition 🎭
      </h1>

      <div className="relative rounded-2xl overflow-hidden glass glow-violet">
        <video
          ref={videoRef}
          autoPlay
          playsInline
          className="w-[640px] h-[480px] bg-black"
        />
        <canvas ref={canvasRef} className="hidden" />

        {prediction && prediction.emotion && (
          <div className="absolute top-4 right-4 bg-black/70 backdrop-blur-md rounded-xl p-4 min-w-[200px]">
            <div className="flex items-center gap-3 mb-2">
              <span className="text-5xl">{getEmotionEmoji(prediction.emotion)}</span>
              <div>
                <p className={`text-2xl font-bold ${getEmotionColor(prediction.emotion)}`}>
                  {prediction.emotion.toUpperCase()}
                </p>
                <p className="text-white text-sm">
                  {(prediction.confidence * 100).toFixed(1)}% confident
                </p>
              </div>
            </div>

            <div className="mt-3 space-y-1">
              {Object.entries(prediction.all_predictions).length > 0 &&
                Object.entries(prediction.all_predictions)
                  .sort((a, b) => b[1] - a[1])
                  .slice(0, 3)
                  .map(([emotion, prob]) => (
                    <div key={emotion} className="flex justify-between text-xs text-gray-300">
                      <span>{emotion}</span>
                      <span>{(prob * 100).toFixed(0)}%</span>
                    </div>
                  ))}
            </div>
          </div>
        )}

        {prediction && prediction.error === 'no_face_detected' && (
          <div className="absolute top-4 right-4 bg-red-500/90 backdrop-blur-md rounded-xl p-4 max-w-[250px]">
            <div className="flex items-center gap-2 mb-2">
              <span className="text-3xl">⚠️</span>
              <p className="text-white font-bold">Nu văd fața ta!</p>
            </div>
            <p className="text-white text-xs">
              Asigură-te că fața ta e vizibilă în cadru și bine luminată.
            </p>
          </div>
        )}
      </div>

      <div className="flex gap-4">
        <button
          onClick={startWebcam}
          disabled={isStreaming}
          className="btn-primary"
        >
          {isStreaming ? '📹 Streaming...' : '▶️ Start Camera'}
        </button>

        <button
          onClick={stopWebcam}
          disabled={!isStreaming}
          className="btn-danger"
        >
          ⏹️ Stop Camera
        </button>
      </div>
    </div>
  );
}
