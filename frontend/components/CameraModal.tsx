'use client';

import { useRef, useState, useCallback, useEffect } from 'react';
import { Camera } from 'lucide-react';
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Button } from '@/components/ui/button';

interface CameraModalProps {
  isOpen: boolean;
  onClose: () => void;
  onCapture: (base64Image: string) => void;
  title?: string;
  description?: string;
}

export default function CameraModal({
  isOpen,
  onClose,
  onCapture,
  title = "Face Authentication",
  description = "Please ensure your face is clearly visible."
}: CameraModalProps) {
  const videoRef = useRef<HTMLVideoElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [isStreaming, setIsStreaming] = useState(false);
  const [isVideoReady, setIsVideoReady] = useState(false); // true only after first frame
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let stream: MediaStream | null = null;
    if (isOpen) {
      setIsVideoReady(false);
      navigator.mediaDevices.getUserMedia({ video: { width: 640, height: 480 } })
        .then((s) => {
          stream = s;
          if (videoRef.current) {
            videoRef.current.srcObject = s;
            setIsStreaming(true);
            setError(null);
          }
        })
        .catch((err) => {
          console.error("Error accessing camera:", err);
          setError("Cannot access camera! Please check permissions.");
        });
    }

    return () => {
      if (stream) {
        stream.getTracks().forEach((track) => track.stop());
      }
      setIsStreaming(false);
      setIsVideoReady(false);
    };
  }, [isOpen]);

  const handleCapture = useCallback(() => {
    if (!videoRef.current || !canvasRef.current) return;

    const video = videoRef.current;
    const canvas = canvasRef.current;

    const width = video.videoWidth;
    const height = video.videoHeight;

    console.debug('[CameraModal] Capturing frame:', { width, height, readyState: video.readyState });

    if (!width || !height) {
      console.error('[CameraModal] Video dimensions not ready');
      return;
    }

    canvas.width = width;
    canvas.height = height;
    const ctx = canvas.getContext('2d');

    if (ctx) {
      ctx.drawImage(video, 0, 0, width, height);
      const base64 = canvas.toDataURL('image/jpeg', 0.8);

      console.debug('[CameraModal] Captured base64 prefix:', base64.substring(0, 60));

      if (!base64 || base64 === 'data:,') {
        console.error('[CameraModal] Canvas produced empty data URI');
        return;
      }

      onCapture(base64);
      onClose();
    }
  }, [onCapture, onClose]);

  return (
    <Dialog open={isOpen} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="sm:max-w-md bg-[#111113] border-white/10 text-white">
        <DialogHeader>
          <DialogTitle className="text-white">{title}</DialogTitle>
          <p className="text-sm text-zinc-400">{description}</p>
        </DialogHeader>

        <div className="relative rounded-xl overflow-hidden bg-black aspect-video flex items-center justify-center border border-white/5 shadow-inner mt-4">
          {error ? (
            <p className="text-red-400 text-sm text-center px-4">{error}</p>
          ) : (
            <>
              <video
                ref={videoRef}
                autoPlay
                playsInline
                onLoadedData={() => setIsVideoReady(true)}
                className="w-full h-full object-cover scale-x-[-1]"
              />
              <canvas ref={canvasRef} className="hidden" />
            </>
          )}
        </div>

        <div className="flex justify-end gap-3 mt-6">
          <Button variant="ghost" onClick={onClose} className="text-zinc-400 hover:text-white hover:bg-white/5">
            Cancel
          </Button>
          <Button onClick={handleCapture} disabled={!isVideoReady || !!error} className="bg-white text-black hover:bg-zinc-200">
            <Camera className="w-4 h-4 mr-2" />
            {isStreaming && !isVideoReady ? 'Camera loading...' : 'Take Photo'}
          </Button>
        </div>
      </DialogContent>
    </Dialog>
  );
}
