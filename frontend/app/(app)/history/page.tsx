'use client';

import { useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { emotionApi, ApiError } from '@/lib/api';
import type { EmotionResponse, Page } from '@/types/api';
import { History, ChevronLeft, ChevronRight, Sparkles } from 'lucide-react';

const EMOTION_EMOJI: Record<string, string> = {
  HAPPY:'😊',SAD:'😢',ANGRY:'😠',FEARFUL:'😨',
  DISGUSTED:'🤢',SURPRISED:'😲',NEUTRAL:'😐',CONTEMPT:'😤',
};

export default function HistoryPage() {
  const router = useRouter();
  const [data, setData]     = useState<Page<EmotionResponse> | null>(null);
  const [page, setPage]     = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError]   = useState<string | null>(null);

  const load = async (p: number) => {
    setLoading(true); setError(null);
    try { const r = await emotionApi.getHistory(p, 15); setData(r); setPage(p); }
    catch (e) { setError(e instanceof ApiError ? e.message : 'Failed to load history.'); }
    finally { setLoading(false); }
  };

  useEffect(() => { load(0); }, []);

  const totalPages = data?.totalPages ?? 0;

  return (
    <div style={{ height: '100%', overflowY: 'auto', padding: 'clamp(16px,4vw,28px) clamp(16px,5vw,40px) 40px' }}>

      {/* Header */}
      <div style={{ marginBottom: 28 }}>
        <h1 style={{ fontSize: 26, fontWeight: 800, color: '#0a0a0a', letterSpacing: '-0.5px', margin: 0 }}>Session History</h1>
        <p style={{ fontSize: 13, color: '#71717a', marginTop: 5 }}>Review your past emotion detections. Click a row to see its recommendations.</p>
      </div>

      {error && (
        <div style={{ padding: '14px 18px', background: '#fef2f2', border: '1px solid #fecaca', borderRadius: 14, marginBottom: 24 }}>
          <p style={{ fontSize: 13, color: '#dc2626', fontWeight: 500, margin: 0 }}>{error}</p>
        </div>
      )}

      {/* Table card — horizontally scrollable on small screens */}
      <div style={{ overflowX: 'auto', WebkitOverflowScrolling: 'touch', borderRadius: 20, border: '1px solid rgba(0,0,0,0.07)', boxShadow: '0 1px 4px rgba(0,0,0,0.05)' }}>
      <div style={{ background: '#fff', borderRadius: 20, overflow: 'hidden', minWidth: 520 }}>
        {/* Table head */}
        <div style={{ display: 'grid', gridTemplateColumns: '80px 1fr 140px 160px 100px', padding: '12px 24px', borderBottom: '1px solid rgba(0,0,0,0.06)', background: '#fafafa' }}>
          {['ID', 'Emotion', 'Confidence', 'Date', 'Time'].map(h => (
            <span key={h} style={{ fontSize: 10, fontWeight: 700, color: '#a1a1aa', textTransform: 'uppercase', letterSpacing: '0.08em' }}>{h}</span>
          ))}
        </div>

        {/* Rows */}
        {loading ? (
          Array.from({ length: 8 }).map((_, i) => (
            <div key={i} style={{ display: 'grid', gridTemplateColumns: '80px 1fr 140px 160px 100px', padding: '14px 24px', borderBottom: '1px solid rgba(0,0,0,0.04)', gap: 8 }}>
              {[40, 100, 60, 90, 50].map((w, j) => (
                <div key={j} style={{ height: 14, background: '#f4f4f5', borderRadius: 7, width: `${w}%`, animation: 'shimmer 1.5s ease infinite', backgroundImage: 'linear-gradient(90deg,#f4f4f5 25%,#eaeaea 50%,#f4f4f5 75%)', backgroundSize: '200% 100%' }} />
              ))}
            </div>
          ))
        ) : data?.content.length === 0 ? (
          <div style={{ padding: '60px 24px', textAlign: 'center' }}>
            <div style={{ fontSize: 40, marginBottom: 12 }}>📭</div>
            <p style={{ fontSize: 14, color: '#a1a1aa', fontWeight: 500 }}>No sessions yet. Run emotion detection on the Home page.</p>
          </div>
        ) : data?.content.map((r, idx) => {
          const dt = new Date(r.timestamp);
          const emoji = EMOTION_EMOJI[r.emotion] || '🎭';
          return (
            <div
              key={r.id}
              onClick={() => router.push(`/recommendations?emotionId=${r.id}`)}
              style={{
                display: 'grid', gridTemplateColumns: '80px 1fr 140px 160px 100px',
                padding: '14px 24px', borderBottom: idx < (data?.content.length ?? 0) - 1 ? '1px solid rgba(0,0,0,0.04)' : 'none',
                cursor: 'pointer', transition: 'background 0.15s', alignItems: 'center',
              }}
              onMouseEnter={e => (e.currentTarget.style.background = '#fafafa')}
              onMouseLeave={e => (e.currentTarget.style.background = 'transparent')}
            >
              <span style={{ fontSize: 12, color: '#a1a1aa', fontFamily: 'monospace' }}>#{r.id}</span>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <span style={{ fontSize: 20 }}>{emoji}</span>
                <span style={{ fontSize: 13, fontWeight: 700, color: '#0a0a0a', textTransform: 'capitalize', letterSpacing: '0.01em' }}>
                  {r.emotion.charAt(0) + r.emotion.slice(1).toLowerCase()}
                </span>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <div style={{ flex: 1, maxWidth: 80, height: 5, borderRadius: 999, background: '#f0f0f0', overflow: 'hidden' }}>
                  <div style={{ height: '100%', background: '#0a0a0a', borderRadius: 999, width: `${r.confidence}%` }} />
                </div>
                <span style={{ fontSize: 12, fontWeight: 600, color: '#52525b' }}>{r.confidence.toFixed(0)}%</span>
              </div>
              <span style={{ fontSize: 12, color: '#71717a' }}>{dt.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' })}</span>
              <span style={{ fontSize: 12, color: '#a1a1aa' }}>{dt.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</span>
            </div>
          );
        })}
      </div>
      </div>

      {/* Pagination */}
      {totalPages > 1 && (
        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginTop: 20 }}>
          <span style={{ fontSize: 12, color: '#a1a1aa' }}>
            Page {page + 1} of {totalPages} — {data?.totalElements} total sessions
          </span>
          <div style={{ display: 'flex', gap: 8 }}>
            {[
              { label: <ChevronLeft style={{width:14,height:14}} />, disabled: page === 0, action: () => load(page - 1) },
              { label: <ChevronRight style={{width:14,height:14}} />, disabled: page >= totalPages - 1, action: () => load(page + 1) },
            ].map((btn, i) => (
              <button key={i} onClick={btn.action} disabled={btn.disabled || loading} style={{
                width: 34, height: 34, borderRadius: 10, border: '1px solid rgba(0,0,0,0.1)',
                background: btn.disabled ? '#f4f4f5' : '#0a0a0a',
                color: btn.disabled ? '#c4c4c4' : '#fff',
                cursor: btn.disabled ? 'not-allowed' : 'pointer',
                display: 'flex', alignItems: 'center', justifyContent: 'center', transition: 'opacity 0.15s',
              }}>
                {btn.label}
              </button>
            ))}
          </div>
        </div>
      )}

      <style>{`@keyframes shimmer{0%{background-position:200% 0}100%{background-position:-200% 0}}`}</style>
    </div>
  );
}
