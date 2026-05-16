'use client';

import { useEffect, useState } from 'react';
import { useSearchParams, useRouter } from 'next/navigation';
import Link from 'next/link';
import { ThumbsUp, ThumbsDown, Sparkles, Film, Music2, ArrowLeft } from 'lucide-react';
import { recommendationApi, ApiError } from '@/lib/api';
import type { RecommendationResponse, RecommendationFeedback } from '@/types/api';

const EMOTION_EMOJI: Record<string, string> = {
  HAPPY:'😊',SAD:'😢',ANGRY:'😠',FEARFUL:'😨',
  DISGUSTED:'🤢',SURPRISED:'😲',NEUTRAL:'😐',CONTEMPT:'😤',
};

function Card({ item, onFeedback }: { item: RecommendationResponse; onFeedback: (id: number, f: RecommendationFeedback) => void }) {
  const [hovered, setHovered] = useState(false);
  return (
    <div
      onMouseEnter={() => setHovered(true)}
      onMouseLeave={() => setHovered(false)}
      style={{
        borderRadius: 16, overflow: 'hidden', background: '#fff', cursor: 'default',
        border: '1px solid rgba(0,0,0,0.07)',
        boxShadow: hovered ? '0 12px 36px rgba(0,0,0,0.15)' : '0 1px 4px rgba(0,0,0,0.05)',
        transform: hovered ? 'translateY(-3px)' : 'none',
        transition: 'box-shadow 0.25s ease, transform 0.25s ease',
        display: 'flex', flexDirection: 'column', height: '100%'
      }}
    >
      {/* Image */}
      <div style={{ position: 'relative', aspectRatio: '1/1', overflow: 'hidden', background: '#f4f4f5', flexShrink: 0 }}>
        {item.thumbnailUrl ? (
          <img src={item.thumbnailUrl} alt={item.title}
            style={{ width: '100%', height: '100%', objectFit: 'cover',
              transform: hovered ? 'scale(1.05)' : 'scale(1)', transition: 'transform 0.5s ease' }}
          />
        ) : (
          <div style={{ position: 'absolute', inset: 0, display: 'flex', alignItems: 'center', justifyContent: 'center', flexDirection: 'column', gap: 6 }}>
            <Sparkles style={{ width: 28, height: 28, color: '#d4d4d8' }} />
          </div>
        )}
        {/* Score badge */}
        <div style={{
          position: 'absolute', top: 8, left: 8,
          background: 'rgba(0,0,0,0.78)', backdropFilter: 'blur(8px)',
          borderRadius: 8, padding: '3px 8px',
        }}>
          <span style={{ fontSize: 10, fontWeight: 800, color: '#fff', letterSpacing: '0.06em' }}>
            {(item.score * 100).toFixed(0)}%
          </span>
        </div>
        {/* Feedback overlay on hover */}
        {hovered && (
          <div style={{
            position: 'absolute', bottom: 0, left: 0, right: 0,
            background: 'linear-gradient(to top, rgba(0,0,0,0.7) 0%, transparent 100%)',
            padding: '20px 10px 10px', display: 'flex', justifyContent: 'flex-end', gap: 6,
          }}>
            <button onClick={() => onFeedback(item.id, 'LIKED')} style={{
              width: 30, height: 30, borderRadius: 8, border: 'none', cursor: 'pointer',
              background: item.feedback === 'LIKED' ? '#fff' : 'rgba(255,255,255,0.2)',
              display: 'flex', alignItems: 'center', justifyContent: 'center',
            }}>
              <ThumbsUp style={{ width: 13, height: 13, color: item.feedback === 'LIKED' ? '#0a0a0a' : '#fff' }} />
            </button>
            <button onClick={() => onFeedback(item.id, 'DISLIKED')} style={{
              width: 30, height: 30, borderRadius: 8, border: 'none', cursor: 'pointer',
              background: item.feedback === 'DISLIKED' ? '#ef4444' : 'rgba(255,255,255,0.2)',
              display: 'flex', alignItems: 'center', justifyContent: 'center',
            }}>
              <ThumbsDown style={{ width: 13, height: 13, color: '#fff' }} />
            </button>
          </div>
        )}
      </div>
      {/* Info */}
      <div style={{ padding: '10px 12px 12px', display: 'flex', flexDirection: 'column', flex: 1 }}>
        <p style={{ fontSize: 13, fontWeight: 600, color: '#0a0a0a', margin: 0, lineHeight: 1.35,
          display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden' }}>
          {item.title}
        </p>
        <div style={{ marginTop: 'auto' }}>
          {(item.artist || item.director) && (
            <p style={{ fontSize: 11, color: '#a1a1aa', marginTop: 6, fontWeight: 500,
              overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
              {item.artist || `Dir. ${item.director}`}
            </p>
          )}
        </div>
      </div>
    </div>
  );
}

function SkeletonCard() {
  return (
    <div style={{ borderRadius: 16, overflow: 'hidden', background: '#fff', border: '1px solid rgba(0,0,0,0.07)' }}>
      <div style={{ aspectRatio: '1/1', background: '#f4f4f5', animation: 'shimmer 1.5s ease infinite', backgroundSize: '200% 100%',
        backgroundImage: 'linear-gradient(90deg, #f4f4f5 25%, #eaeaea 50%, #f4f4f5 75%)' }} />
      <div style={{ padding: '10px 12px 14px', display: 'flex', flexDirection: 'column', gap: 6 }}>
        <div style={{ height: 12, background: '#f4f4f5', borderRadius: 6, width: '75%' }} />
        <div style={{ height: 10, background: '#f4f4f5', borderRadius: 6, width: '50%' }} />
      </div>
    </div>
  );
}

export default function RecommendationsPage() {
  const searchParams = useSearchParams();
  const router = useRouter();
  const emotionId = searchParams.get('emotionId');
  const [movies, setMovies] = useState<RecommendationResponse[]>([]);
  const [music, setMusic]   = useState<RecommendationResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError]     = useState<string | null>(null);
  const [emotion, setEmotion] = useState<string | null>(null);

  const onFeedback = async (id: number, feedback: RecommendationFeedback) => {
    try {
      const u = await recommendationApi.submitFeedback(id, feedback);
      setMovies(p => p.map(m => m.id === id ? { ...m, feedback: u.feedback } : m));
      setMusic(p  => p.map(m => m.id === id ? { ...m, feedback: u.feedback } : m));
    } catch {}
  };

  useEffect(() => {
    const load = async () => {
      if (!emotionId) {
        try {
          const [mp, sp] = await Promise.all([
            recommendationApi.getHistory('MOVIE', 0, 10),
            recommendationApi.getHistory('MUSIC', 0, 10),
          ]);
          setMovies(mp.content); setMusic(sp.content);
        } catch (e) { setError(e instanceof ApiError ? e.message : 'Failed to load.'); }
        setLoading(false); return;
      }
      const stored = sessionStorage.getItem('latestRecommendations');
      if (stored) {
        try {
          const recs: RecommendationResponse[] = JSON.parse(stored);
          if (recs[0]?.emotion?.emotion) setEmotion(recs[0].emotion.emotion);
          setMovies(recs.filter(r => r.type === 'MOVIE'));
          setMusic(recs.filter(r => r.type === 'MUSIC'));
        } catch { setError('Failed to parse recommendations.'); }
      } else { setError('No recommendations found. Generate them from Home.'); }
      setLoading(false);
    };
    load();
  }, [emotionId]);

  const hasContent = movies.length > 0 || music.length > 0;

  return (
    <div style={{ height: '100%', overflowY: 'auto', padding: 'clamp(16px,4vw,28px) clamp(16px,5vw,40px) 40px' }}>

      {/* Header */}
      <div style={{ display: 'flex', alignItems: 'flex-start', justifyContent: 'space-between', marginBottom: 32, flexWrap: 'wrap', gap: 16 }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
          {emotion && (
            <div style={{
              width: 56, height: 56, borderRadius: 16, display: 'flex', alignItems: 'center', justifyContent: 'center',
              background: '#0a0a0a', fontSize: 28, flexShrink: 0,
            }}>
              {EMOTION_EMOJI[emotion] || '🎭'}
            </div>
          )}
          <div>
            <h1 style={{ fontSize: 26, fontWeight: 800, color: '#0a0a0a', letterSpacing: '-0.5px', margin: 0 }}>Recommendations</h1>
            <p style={{ fontSize: 13, color: '#71717a', marginTop: 4 }}>
              {emotion
                ? <>Curated for your <strong style={{ color: '#0a0a0a', textTransform: 'uppercase', letterSpacing: '0.04em', fontSize: 12 }}>{emotion}</strong> mood</>
                : 'Your latest personalised content'}
            </p>
          </div>
        </div>
        <button onClick={() => router.push('/home')} style={{
          display: 'flex', alignItems: 'center', gap: 8, padding: '10px 18px',
          background: '#0a0a0a', color: '#fff', border: 'none', borderRadius: 12,
          fontSize: 13, fontWeight: 600, cursor: 'pointer', boxShadow: '0 2px 8px rgba(0,0,0,0.2)', transition: 'opacity 0.15s',
        }}
          onMouseEnter={e => (e.currentTarget.style.opacity = '0.8')}
          onMouseLeave={e => (e.currentTarget.style.opacity = '1')}
        >
          <Sparkles style={{ width: 14, height: 14 }} /> Detect again
        </button>
      </div>

      {/* Error */}
      {error && (
        <div style={{ padding: '14px 18px', background: '#fef2f2', border: '1px solid #fecaca', borderRadius: 14, marginBottom: 24 }}>
          <p style={{ fontSize: 13, color: '#dc2626', fontWeight: 500, margin: 0 }}>{error}</p>
        </div>
      )}

      {/* Empty state */}
      {!loading && !error && !hasContent && (
        <div style={{ textAlign: 'center', padding: '80px 0', display: 'flex', flexDirection: 'column', alignItems: 'center', gap: 20 }}>
          <div style={{ width: 72, height: 72, borderRadius: 20, background: '#f4f4f5', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
            <Sparkles style={{ width: 32, height: 32, color: '#d4d4d8' }} />
          </div>
          <div>
            <h2 style={{ fontSize: 20, fontWeight: 700, color: '#0a0a0a', margin: '0 0 8px' }}>Nothing here yet</h2>
            <p style={{ fontSize: 13, color: '#a1a1aa', maxWidth: 300, margin: '0 auto' }}>
              Detect your emotion on the Home page to get personalised picks.
            </p>
          </div>
          <Link href="/home">
            <button style={{ display: 'flex', alignItems: 'center', gap: 8, padding: '12px 24px', background: '#0a0a0a', color: '#fff', border: 'none', borderRadius: 14, fontSize: 14, fontWeight: 700, cursor: 'pointer', boxShadow: '0 4px 14px rgba(0,0,0,0.2)' }}>
              <Sparkles style={{ width: 16, height: 16 }} /> Start detecting
            </button>
          </Link>
        </div>
      )}

      {/* Sections */}
      {(loading || hasContent) && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 36 }}>

          {/* Movies */}
          <section>
            <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 16 }}>
              <div style={{ width: 34, height: 34, borderRadius: 10, background: '#0a0a0a', display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                <Film style={{ width: 16, height: 16, color: '#fff' }} />
              </div>
              <div>
                <h2 style={{ fontSize: 16, fontWeight: 700, color: '#0a0a0a', margin: 0 }}>Movies</h2>
                <p style={{ fontSize: 11, color: '#a1a1aa', margin: 0 }}>{loading ? 'Loading…' : `${movies.length} picks`}</p>
              </div>
            </div>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(180px, 1fr))', gap: 14 }}>
              {loading
                ? Array.from({ length: 5 }).map((_, i) => <SkeletonCard key={i} />)
                : movies.map((m, i) => (
                    <div key={m.id} style={{ animation: `fadeUp 0.4s ease ${i * 40}ms both` }}>
                      <Card item={m} onFeedback={onFeedback} />
                    </div>
                  ))}
            </div>
          </section>

          {/* Music */}
          <section>
            <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 16 }}>
              <div style={{ width: 34, height: 34, borderRadius: 10, background: '#0a0a0a', display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                <Music2 style={{ width: 16, height: 16, color: '#fff' }} />
              </div>
              <div>
                <h2 style={{ fontSize: 16, fontWeight: 700, color: '#0a0a0a', margin: 0 }}>Music</h2>
                <p style={{ fontSize: 11, color: '#a1a1aa', margin: 0 }}>{loading ? 'Loading…' : `${music.length} tracks`}</p>
              </div>
            </div>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(180px, 1fr))', gap: 14 }}>
              {loading
                ? Array.from({ length: 5 }).map((_, i) => <SkeletonCard key={i} />)
                : music.map((m, i) => (
                    <div key={m.id} style={{ animation: `fadeUp 0.4s ease ${i * 40}ms both` }}>
                      <Card item={m} onFeedback={onFeedback} />
                    </div>
                  ))}
            </div>
          </section>
        </div>
      )}

      <style>{`
        @keyframes fadeUp { from { opacity:0; transform:translateY(12px); } to { opacity:1; transform:none; } }
        @keyframes shimmer { 0%{background-position:200% 0} 100%{background-position:-200% 0} }
      `}</style>
    </div>
  );
}
