'use client';

import { useRef, useState, useCallback } from 'react';
import { useRouter } from 'next/navigation';
import { emotionApi, recommendationApi, ApiError } from '@/lib/api';
import { ALL_EMOTIONS } from '@/types/api';
import type { Emotion, EmotionResponse } from '@/types/api';
import { Camera, CameraOff, ScanFace, Sparkles, ChevronDown } from 'lucide-react';

const EMOTION_META: Record<string, { emoji: string; color: string }> = {
  HAPPY: { emoji: '😊', color: '#16a34a' },
  SAD: { emoji: '😢', color: '#2563eb' },
  ANGRY: { emoji: '😠', color: '#dc2626' },
  FEARFUL: { emoji: '😨', color: '#7c3aed' },
  DISGUSTED: { emoji: '🤢', color: '#65a30d' },
  SURPRISED: { emoji: '😲', color: '#d97706' },
  NEUTRAL: { emoji: '😐', color: '#52525b' },
  CONTEMPT: { emoji: '😤', color: '#be123c' },
};

export default function HomePage() {
  const videoRef = useRef<HTMLVideoElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const streamRef = useRef<MediaStream | null>(null);
  const [isCameraOn, setIsCameraOn] = useState(false);
  const [isDetecting, setIsDetecting] = useState(false);
  const [isGenerating, setIsGenerating] = useState(false);
  const [detected, setDetected] = useState<EmotionResponse | null>(null);
  const [manual, setManual] = useState<Emotion | ''>('');
  const [error, setError] = useState<string | null>(null);
  const [camError, setCamError] = useState<string | null>(null);
  const [selectOpen, setSelectOpen] = useState(false);
  const router = useRouter();

  const startCamera = async () => {
    setCamError(null);
    try {
      const s = await navigator.mediaDevices.getUserMedia({ video: { width: 1280, height: 720 } });
      streamRef.current = s;
      if (videoRef.current) videoRef.current.srcObject = s;
      setIsCameraOn(true);
    } catch { setCamError('Camera access denied. Check browser permissions.'); }
  };

  const stopCamera = () => {
    streamRef.current?.getTracks().forEach(t => t.stop());
    streamRef.current = null;
    if (videoRef.current) videoRef.current.srcObject = null;
    setIsCameraOn(false);
    setDetected(null);
  };

  const captureFrame = useCallback((): Promise<Blob | null> => new Promise(resolve => {
    if (!videoRef.current || !canvasRef.current) return resolve(null);
    const c = canvasRef.current;
    c.width = videoRef.current.videoWidth;
    c.height = videoRef.current.videoHeight;
    c.getContext('2d')?.drawImage(videoRef.current, 0, 0);
    c.toBlob(b => resolve(b), 'image/jpeg', 0.85);
  }), []);

  const detect = async () => {
    setError(null); setIsDetecting(true);
    try {
      const blob = await captureFrame();
      if (!blob) throw new Error('Failed to capture frame.');
      const r = await emotionApi.recognize(blob);
      setDetected(r); setManual('');
    } catch (err) {
      const msg = err instanceof ApiError ? err.message : (err instanceof Error ? err.message : 'Detection failed.');
      setError(msg.toLowerCase().includes('no face') ? 'No face detected. Look directly at the camera.' : msg);
    } finally { setIsDetecting(false); }
  };

  const getRecs = async () => {
    setError(null); setIsGenerating(true);
    try {
      let id = detected?.id ?? null;
      if (!id && manual) { const r = await emotionApi.recordManual(manual); id = r.id; setDetected(r); }
      if (!id) { setError('Select or detect an emotion first.'); setIsGenerating(false); return; }
      const recs = await recommendationApi.generate(id);
      sessionStorage.setItem('latestRecommendations', JSON.stringify(recs));
      router.push(`/recommendations?emotionId=${id}`);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to generate recommendations.');
    } finally { setIsGenerating(false); }
  };

  const active = detected?.emotion ?? (manual || null);
  const meta = active ? EMOTION_META[active] : null;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', minHeight: '100%' }}>

      {/* ── Header strip ─────────────────────────────────── */}
      <div style={{ padding: 'clamp(16px,4vw,28px) clamp(16px,5vw,40px) 20px', flexShrink: 0, display: 'flex', alignItems: 'flex-end', justifyContent: 'space-between', flexWrap: 'wrap', gap: 8 }}>
        <div>
          <h1 style={{ fontSize: '26px', fontWeight: 800, color: '#0a0a0a', letterSpacing: '-0.5px', margin: 0 }}>Emotion Detection</h1>
          <p style={{ fontSize: '13px', color: '#71717a', marginTop: '4px' }}>Point the camera at your face and detect your current mood</p>
        </div>
        <span style={{ fontSize: '12px', color: '#a1a1aa', fontFamily: 'monospace' }}>
          {new Date().toLocaleDateString('en-US', { weekday: 'short', month: 'short', day: 'numeric' })}
        </span>
      </div>

      {/* ── Main two-column area ──────────────────────────── */}
      <div style={{ flex: 1, display: 'flex', flexWrap: 'wrap', gap: '16px', padding: '0 clamp(16px,5vw,40px) 28px', minHeight: 0 }}>

        {/* Camera column */}
        <div style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: '12px', minWidth: 0, minWidth: 'min(100%, 300px)' }}>

          {/* Camera viewport — fills all remaining height */}
          <div style={{
            flex: 1, position: 'relative', borderRadius: '20px', overflow: 'hidden', minHeight: 260,
            background: 'linear-gradient(160deg, #141414 0%, #0d0d0d 55%, #101827 100%)',
          }}>
            <video ref={videoRef} autoPlay playsInline muted
              style={{
                position: 'absolute', inset: 0, width: '100%', height: '100%', objectFit: 'cover',
                opacity: isCameraOn ? 1 : 0, transition: 'opacity 0.5s ease'
              }}
            />
            <canvas ref={canvasRef} style={{ display: 'none' }} />

            {/* Off-state placeholder */}
            {!isCameraOn && (
              <>
                <div style={{
                  position: 'absolute', top: '50%', left: '50%',
                  transform: 'translate(-50%, -50%)',
                  display: 'flex', flexDirection: 'column', alignItems: 'center', gap: '16px',
                }}>
                  <div style={{
                    width: 72, height: 72, borderRadius: 18,
                    background: 'rgba(255,255,255,0.06)',
                    border: '1px solid rgba(255,255,255,0.12)',
                    display: 'flex', alignItems: 'center', justifyContent: 'center',
                  }}>
                    <Camera style={{ width: 30, height: 30, color: 'rgba(255,255,255,0.3)' }} />
                  </div>
                  <div style={{ textAlign: 'center' }}>
                    <p style={{ color: 'rgba(255,255,255,0.55)', fontWeight: 600, fontSize: 15, margin: 0 }}>Camera is off</p>
                    <p style={{ color: 'rgba(255,255,255,0.2)', fontSize: 13, marginTop: 6 }}>Press Start Camera below</p>
                  </div>
                </div>
              </>
            )}

            {/* LIVE badge */}
            {isCameraOn && (
              <div style={{
                position: 'absolute', top: 16, left: 16,
                display: 'flex', alignItems: 'center', gap: 7,
                background: 'rgba(0,0,0,0.55)', backdropFilter: 'blur(10px)',
                borderRadius: 20, padding: '6px 14px',
                border: '1px solid rgba(255,255,255,0.1)',
              }}>
                <div style={{ width: 7, height: 7, borderRadius: '50%', background: '#f87171', animation: 'pulse 2s infinite' }} />
                <span style={{ color: '#fff', fontSize: 11, fontWeight: 700, letterSpacing: '0.08em' }}>LIVE</span>
              </div>
            )}

            {/* Detecting overlay */}
            {isDetecting && (
              <div style={{
                position: 'absolute', inset: 0,
                background: 'rgba(0,0,0,0.6)', backdropFilter: 'blur(6px)',
                display: 'flex', flexDirection: 'column', alignItems: 'center', justifyContent: 'center', gap: 14,
              }}>
                <div style={{ width: 48, height: 48, borderRadius: '50%', border: '3px solid rgba(255,255,255,0.15)', borderTopColor: '#fff', animation: 'spin 0.8s linear infinite' }} />
                <p style={{ color: 'rgba(255,255,255,0.8)', fontSize: 14, fontWeight: 600 }}>Analyzing your emotion…</p>
              </div>
            )}

            {/* Camera error */}
            {camError && (
              <div style={{
                position: 'absolute', bottom: 16, left: 16, right: 16,
                background: 'rgba(220,38,38,0.9)', backdropFilter: 'blur(8px)',
                borderRadius: 12, padding: '12px 16px',
              }}>
                <p style={{ color: '#fff', fontSize: 13, fontWeight: 500 }}>{camError}</p>
              </div>
            )}
          </div>

          {/* Controls bar */}
          <div style={{
            flexShrink: 0, display: 'flex', alignItems: 'center', gap: 10,
            background: '#fff', borderRadius: 16, padding: '14px 20px',
            border: '1px solid rgba(0,0,0,0.07)', boxShadow: '0 1px 3px rgba(0,0,0,0.04)',
          }}>
            {!isCameraOn ? (
              <button onClick={startCamera} style={{
                display: 'flex', alignItems: 'center', gap: 8, padding: '10px 20px',
                background: '#0a0a0a', color: '#fff', border: 'none', borderRadius: 12,
                fontSize: 13, fontWeight: 700, cursor: 'pointer',
                boxShadow: '0 2px 8px rgba(0,0,0,0.25)', transition: 'opacity 0.15s',
              }}
                onMouseEnter={e => (e.currentTarget.style.opacity = '0.85')}
                onMouseLeave={e => (e.currentTarget.style.opacity = '1')}
              >
                <Camera style={{ width: 15, height: 15 }} /> Start Camera
              </button>
            ) : (
              <button onClick={stopCamera} style={{
                display: 'flex', alignItems: 'center', gap: 8, padding: '10px 20px',
                background: '#f4f4f5', color: '#3f3f46', border: '1px solid #e4e4e7',
                borderRadius: 12, fontSize: 13, fontWeight: 600, cursor: 'pointer', transition: 'background 0.15s',
              }}
                onMouseEnter={e => (e.currentTarget.style.background = '#e4e4e7')}
                onMouseLeave={e => (e.currentTarget.style.background = '#f4f4f5')}
              >
                <CameraOff style={{ width: 15, height: 15 }} /> Stop Camera
              </button>
            )}

            <button onClick={detect} disabled={!isCameraOn || isDetecting} style={{
              display: 'flex', alignItems: 'center', gap: 8, padding: '10px 20px',
              background: '#f4f4f5', color: isCameraOn ? '#0a0a0a' : '#a1a1aa',
              border: '1px solid #e4e4e7', borderRadius: 12,
              fontSize: 13, fontWeight: 600, cursor: isCameraOn ? 'pointer' : 'not-allowed',
              transition: 'background 0.15s', opacity: isCameraOn ? 1 : 0.5,
            }}
              onMouseEnter={e => { if (isCameraOn) e.currentTarget.style.background = '#e4e4e7'; }}
              onMouseLeave={e => (e.currentTarget.style.background = '#f4f4f5')}
            >
              <ScanFace style={{ width: 15, height: 15 }} />
              {isDetecting ? 'Detecting…' : 'Detect Emotion'}
            </button>

            <span style={{ marginLeft: 'auto', fontSize: 12, color: '#a1a1aa' }}>
              Position your face clearly in frame
            </span>
          </div>
        </div>

        {/* Results panel */}
        <div style={{
          width: 'min(340px, 100%)', flexShrink: 0, display: 'flex', flexDirection: 'column',
          background: '#fff', borderRadius: 20, overflow: 'hidden',
          border: '1px solid rgba(0,0,0,0.07)', boxShadow: '0 1px 3px rgba(0,0,0,0.04)',
        }}>
          {/* Panel header */}
          <div style={{ padding: '20px 24px 16px', borderBottom: '1px solid rgba(0,0,0,0.06)', flexShrink: 0 }}>
            <p style={{ fontSize: 11, fontWeight: 700, color: '#a1a1aa', textTransform: 'uppercase', letterSpacing: '0.08em', margin: 0 }}>Detection Results</p>
            <h2 style={{ fontSize: 16, fontWeight: 700, color: '#0a0a0a', margin: '4px 0 0' }}>Your Mood</h2>
          </div>

          {/* Scrollable body */}
          <div style={{ flex: 1, overflowY: 'auto', padding: '20px 24px', display: 'flex', flexDirection: 'column', gap: 16, justifyContent: 'space-between' }}>

            {/* Emotion display */}
            {detected && !isDetecting ? (
              <div style={{
                padding: '20px', borderRadius: 16, textAlign: 'center',
                background: 'linear-gradient(135deg, #0a0a0a 0%, #1a1a1a 100%)',
                border: '1px solid rgba(255,255,255,0.08)',
              }}>
                <div style={{ fontSize: 52, marginBottom: 8 }}>{meta?.emoji || '🎭'}</div>
                <p style={{ fontSize: 22, fontWeight: 800, color: '#fff', letterSpacing: '-0.5px', margin: 0 }}>
                  {detected.emotion.charAt(0) + detected.emotion.slice(1).toLowerCase()}
                </p>
                <p style={{ fontSize: 12, color: 'rgba(255,255,255,0.4)', marginTop: 6 }}>
                  {detected.confidence.toFixed(1)}% confidence
                </p>
              </div>
            ) : isDetecting ? (
              <div style={{ padding: '24px 20px', borderRadius: 16, background: '#f4f4f5', textAlign: 'center' }}>
                <div style={{ width: 36, height: 36, borderRadius: '50%', border: '3px solid #e4e4e7', borderTopColor: '#0a0a0a', animation: 'spin 0.8s linear infinite', margin: '0 auto 12px' }} />
                <p style={{ fontSize: 13, fontWeight: 600, color: '#0a0a0a', margin: 0 }}>Scanning…</p>
              </div>
            ) : (
              <div style={{ padding: '28px 20px', borderRadius: 16, background: '#f4f4f5', textAlign: 'center', border: '1.5px dashed #e4e4e7' }}>
                <div style={{ fontSize: 40, marginBottom: 8 }}>🎭</div>
                <p style={{ fontSize: 13, color: '#a1a1aa', fontWeight: 500, margin: 0 }}>No emotion detected yet</p>
                <p style={{ fontSize: 11, color: '#c4c4c4', marginTop: 4 }}>Use the camera or select below</p>
              </div>
            )}

            {/* Divider label */}
            <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
              <div style={{ flex: 1, height: 1, background: '#f0f0f0' }} />
              <span style={{ fontSize: 10, fontWeight: 700, color: '#c4c4c4', letterSpacing: '0.08em', textTransform: 'uppercase' }}>or select manually</span>
              <div style={{ flex: 1, height: 1, background: '#f0f0f0' }} />
            </div>

            {/* Custom emotion selector */}
            <div style={{ position: 'relative' }}>
              <button
                onClick={() => setSelectOpen(o => !o)}
                disabled={isDetecting}
                style={{
                  width: '100%', display: 'flex', alignItems: 'center', justifyContent: 'space-between',
                  padding: '11px 14px', background: '#f4f4f5', border: '1px solid #e4e4e7',
                  borderRadius: 12, cursor: 'pointer', fontSize: 13, fontWeight: 500,
                  color: manual ? '#0a0a0a' : '#a1a1aa', transition: 'border-color 0.15s',
                }}
                onFocus={e => (e.currentTarget.style.borderColor = '#0a0a0a')}
                onBlur={e => (e.currentTarget.style.borderColor = '#e4e4e7')}
              >
                <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                  {manual ? (
                    <><span style={{ fontSize: 18 }}>{EMOTION_META[manual]?.emoji}</span>
                      <span>{manual.charAt(0) + manual.slice(1).toLowerCase()}</span></>
                  ) : 'Choose a mood…'}
                </span>
                <ChevronDown style={{ width: 15, height: 15, color: '#a1a1aa', transform: selectOpen ? 'rotate(180deg)' : 'none', transition: 'transform 0.2s' }} />
              </button>
              {selectOpen && (
                <div style={{
                  position: 'absolute', top: 'calc(100% + 6px)', left: 0, right: 0, zIndex: 50,
                  background: '#fff', border: '1px solid #e4e4e7', borderRadius: 14,
                  boxShadow: '0 8px 30px rgba(0,0,0,0.12)', overflow: 'hidden',
                }}>
                  {ALL_EMOTIONS.map(e => (
                    <button key={e} onClick={() => { setManual(e as Emotion); setDetected(null); setSelectOpen(false); }}
                      style={{
                        width: '100%', display: 'flex', alignItems: 'center', gap: 10,
                        padding: '10px 14px', background: manual === e ? '#f4f4f5' : 'transparent',
                        border: 'none', cursor: 'pointer', fontSize: 13, fontWeight: manual === e ? 600 : 400,
                        color: '#0a0a0a', transition: 'background 0.1s', textAlign: 'left',
                      }}
                      onMouseEnter={e2 => { if (manual !== e) e2.currentTarget.style.background = '#f9f9f9'; }}
                      onMouseLeave={e2 => { if (manual !== e) e2.currentTarget.style.background = 'transparent'; }}
                    >
                      <span style={{ fontSize: 18 }}>{EMOTION_META[e]?.emoji || '🎭'}</span>
                      <span>{e.charAt(0) + e.slice(1).toLowerCase()}</span>
                    </button>
                  ))}
                </div>
              )}
            </div>

            {/* Error */}
            {error && (
              <div style={{ padding: '12px 14px', background: '#fef2f2', border: '1px solid #fecaca', borderRadius: 12 }}>
                <p style={{ fontSize: 12, color: '#dc2626', fontWeight: 500, margin: 0 }}>{error}</p>
              </div>
            )}
          </div>

          {/* Fixed CTA at bottom */}
          <div style={{ padding: '16px 24px', borderTop: '1px solid rgba(0,0,0,0.06)', flexShrink: 0 }}>
            {active && (
              <p style={{ fontSize: 11, color: '#a1a1aa', textAlign: 'center', marginBottom: 10 }}>
                Curating for <strong style={{ color: '#0a0a0a', textTransform: 'uppercase', letterSpacing: '0.04em' }}>{active}</strong>
              </p>
            )}
            <button onClick={getRecs} disabled={!active || isGenerating} style={{
              width: '100%', display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 8,
              padding: '13px', borderRadius: 14, border: 'none', cursor: active ? 'pointer' : 'not-allowed',
              background: active ? '#0a0a0a' : '#e4e4e7', color: active ? '#fff' : '#a1a1aa',
              fontSize: 14, fontWeight: 700, transition: 'all 0.2s',
              boxShadow: active ? '0 4px 14px rgba(0,0,0,0.2)' : 'none',
            }}
              onMouseEnter={e => { if (active) e.currentTarget.style.background = '#222'; }}
              onMouseLeave={e => { if (active) e.currentTarget.style.background = '#0a0a0a'; }}
            >
              {isGenerating ? (
                <><div style={{ width: 16, height: 16, borderRadius: '50%', border: '2px solid rgba(255,255,255,0.3)', borderTopColor: '#fff', animation: 'spin 0.7s linear infinite' }} /> Generating…</>
              ) : (
                <><Sparkles style={{ width: 16, height: 16 }} /> Get Recommendations</>
              )}
            </button>
          </div>
        </div>
      </div>

      <style>{`
        @keyframes spin { to { transform: rotate(360deg); } }
        @keyframes pulse { 0%,100% { opacity:1; } 50% { opacity:0.4; } }
      `}</style>
    </div>
  );
}
