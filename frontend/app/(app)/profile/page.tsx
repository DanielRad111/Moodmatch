'use client';

import { useEffect, useState } from 'react';
import { useAuth } from '@/context/AuthContext';
import { userApi, ApiError } from '@/lib/api';
import type { UserPreference, UserPreferenceRequest, MoodStrategy } from '@/types/api';
import { AsyncArtistSearch } from '@/components/AsyncArtistSearch';
import { Check, Loader2, Save, User as UserIcon, Settings2, ShieldCheck, Mail, Calendar, Music, Film, Mic2, ScanFace } from 'lucide-react';
import CameraModal from '@/components/CameraModal';

const MUSIC_GENRE_OPTIONS = [
  'Acoustic', 'Alternative', 'Ambient', 'Blues', 'Classical', 'Country', 'Dance', 
  'Disco', 'Dubstep', 'EDM', 'Electronic', 'Emo', 'Folk', 'Funk', 'Gospel', 
  'Grunge', 'Hard Rock', 'Heavy Metal', 'Hip-Hop', 'House', 'Indie', 'Jazz', 
  'K-Pop', 'Latin', 'Metal', 'Pop', 'Punk', 'R&B', 'Rap', 'Reggae', 'Reggaeton', 
  'Rock', 'Singer-Songwriter', 'Ska', 'Soul', 'Soundtracks', 'Techno', 'Trance', 'Trap'
].map(g => ({ label: g, value: g.toLowerCase() }));

const MOVIE_GENRE_OPTIONS = [
  'Action', 'Adventure', 'Animation', 'Comedy', 'Crime', 'Documentary', 
  'Drama', 'Family', 'Fantasy', 'History', 'Horror', 'Music', 'Mystery', 
  'Romance', 'Science Fiction', 'TV Movie', 'Thriller', 'War', 'Western'
].map(g => ({ label: g, value: g }));

export default function ProfilePage() {
  const { user, registerFace } = useAuth();

  const [prefs, setPrefs] = useState<UserPreference | null>(null);
  const [isLoadingPrefs, setIsLoadingPrefs] = useState(true);
  
  // Save states
  const [isSavingProfile, setIsSavingProfile] = useState(false);
  const [profileSuccess, setProfileSuccess]   = useState(false);
  const [profileError, setProfileError]       = useState<string | null>(null);

  const [isSavingPrefs, setIsSavingPrefs]     = useState(false);
  const [prefsSuccess, setPrefsSuccess]       = useState(false);
  const [prefsError, setPrefsError]           = useState<string | null>(null);

  // Face auth states
  const [isCameraModalOpen, setIsCameraModalOpen] = useState(false);
  const [isRegisteringFace, setIsRegisteringFace] = useState(false);
  const [faceSuccess, setFaceSuccess] = useState(false);
  const [faceError, setFaceError] = useState<string | null>(null);

  // Profile data
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName]   = useState('');

  // Prefs data
  const [musicGenres, setMusicGenres] = useState<string[]>([]);
  const [movieGenres, setMovieGenres] = useState<string[]>([]);
  const [artists, setArtists]         = useState<string[]>([]);
  const [strategy, setStrategy]       = useState<MoodStrategy>('MATCHING');

  useEffect(() => {
    if (user) {
      setFirstName(user.firstName ?? '');
      setLastName(user.lastName ?? '');
    }
  }, [user]);

  useEffect(() => {
    userApi.getPreferences()
      .then((p) => {
        setPrefs(p);
        setMusicGenres(p.preferredMusicGenres.map(g => g.toLowerCase()));
        setMovieGenres(p.preferredMovieGenres);
        setArtists(p.preferredArtists);
        setStrategy(p.moodStrategy);
      })
      .catch((err) => setPrefsError(err instanceof ApiError ? err.message : 'Failed to load preferences.'))
      .finally(() => setIsLoadingPrefs(false));
  }, []);

  const handleSaveProfile = async () => {
    setProfileError(null); setProfileSuccess(false); setIsSavingProfile(true);
    try {
      const updated = await userApi.updateMe({ firstName: firstName || undefined, lastName: lastName || undefined });
      const stored = sessionStorage.getItem('user');
      if (stored) {
        try {
          const parsed = JSON.parse(stored);
          sessionStorage.setItem('user', JSON.stringify({ ...parsed, firstName: updated.firstName, lastName: updated.lastName }));
        } catch { /* ignore */ }
      }
      setProfileSuccess(true); setTimeout(() => setProfileSuccess(false), 3000);
    } catch (err) { setProfileError(err instanceof ApiError ? err.message : 'Failed to save profile.'); }
    finally { setIsSavingProfile(false); }
  };

  const handleSavePrefs = async () => {
    setPrefsError(null); setPrefsSuccess(false); setIsSavingPrefs(true);
    try {
      await userApi.updatePreferences({
        preferredMusicGenres: musicGenres, preferredMovieGenres: movieGenres,
        preferredArtists: artists, moodStrategy: strategy,
      });
      setPrefsSuccess(true); setTimeout(() => setPrefsSuccess(false), 3000);
    } catch (err) { setPrefsError(err instanceof ApiError ? err.message : 'Failed to save preferences.'); }
    finally { setIsSavingPrefs(false); }
  };

  const handleRegisterFace = async (base64Image: string) => {
    setIsRegisteringFace(true);
    setFaceError(null);
    setFaceSuccess(false);
    try {
      await registerFace(base64Image);
      setFaceSuccess(true);
      setTimeout(() => setFaceSuccess(false), 3000);
    } catch (err) {
      setFaceError(err instanceof ApiError ? err.message : 'Failed to register face.');
    } finally {
      setIsRegisteringFace(false);
    }
  };

  const dt = user?.createdAt ? new Date(user.createdAt) : null;

  return (
    <div style={{ height: '100%', overflowY: 'auto', padding: 'clamp(16px,4vw,28px) clamp(16px,5vw,40px) 40px' }}>
      
      {/* Header */}
      <div style={{ marginBottom: 32 }}>
        <h1 style={{ fontSize: 28, fontWeight: 800, color: '#0a0a0a', letterSpacing: '-0.5px', margin: 0 }}>Settings</h1>
        <p style={{ fontSize: 13, color: '#71717a', marginTop: 5 }}>Manage your account details and fine-tune your recommendation algorithm.</p>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 300px), 1fr))', gap: 32, alignItems: 'start' }}>
        
        {/* LEFT COLUMN: Profile & Account */}
        <div style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
          
          {/* Account Card */}
          <div style={{ background: '#fff', borderRadius: 20, padding: 24, border: '1px solid rgba(0,0,0,0.07)', boxShadow: '0 1px 4px rgba(0,0,0,0.05)' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 20 }}>
              <div style={{ width: 40, height: 40, borderRadius: 12, background: '#f4f4f5', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                <ShieldCheck style={{ width: 20, height: 20, color: '#0a0a0a' }} />
              </div>
              <div>
                <h2 style={{ fontSize: 16, fontWeight: 700, color: '#0a0a0a', margin: 0 }}>Account Status</h2>
                <p style={{ fontSize: 12, color: '#a1a1aa', margin: 0 }}>Your active subscription details</p>
              </div>
            </div>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12, padding: 16, background: '#fafafa', borderRadius: 14, border: '1px solid rgba(0,0,0,0.04)' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, color: '#71717a' }}><UserIcon style={{ width: 14, height: 14 }} /> <span style={{ fontSize: 13, fontWeight: 500 }}>Username</span></div>
                <span style={{ fontSize: 13, fontWeight: 700, color: '#0a0a0a' }}>{user?.username ?? '—'}</span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, color: '#71717a' }}><Mail style={{ width: 14, height: 14 }} /> <span style={{ fontSize: 13, fontWeight: 500 }}>Email</span></div>
                <span style={{ fontSize: 13, fontWeight: 700, color: '#0a0a0a' }}>{user?.email ?? '—'}</span>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, color: '#71717a' }}><Calendar style={{ width: 14, height: 14 }} /> <span style={{ fontSize: 13, fontWeight: 500 }}>Member Since</span></div>
                <span style={{ fontSize: 13, fontWeight: 700, color: '#0a0a0a' }}>{dt ? dt.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' }) : '—'}</span>
              </div>
            </div>
          </div>

          {/* Profile Card */}
          <div style={{ background: '#fff', borderRadius: 20, padding: 24, border: '1px solid rgba(0,0,0,0.07)', boxShadow: '0 1px 4px rgba(0,0,0,0.05)' }}>
            <h2 style={{ fontSize: 16, fontWeight: 700, color: '#0a0a0a', marginBottom: 20 }}>Personal Info</h2>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                <label style={{ fontSize: 11, fontWeight: 700, color: '#a1a1aa', textTransform: 'uppercase', letterSpacing: '0.08em' }}>First Name</label>
                <input type="text" value={firstName} onChange={e => setFirstName(e.target.value)} disabled={isSavingProfile}
                  style={{ width: '100%', padding: '10px 14px', borderRadius: 12, border: '1px solid #e4e4e7', background: '#fafafa', fontSize: 14, outline: 'none', transition: 'border-color 0.2s' }}
                  onFocus={e => e.currentTarget.style.borderColor = '#0a0a0a'} onBlur={e => e.currentTarget.style.borderColor = '#e4e4e7'}
                />
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                <label style={{ fontSize: 11, fontWeight: 700, color: '#a1a1aa', textTransform: 'uppercase', letterSpacing: '0.08em' }}>Last Name</label>
                <input type="text" value={lastName} onChange={e => setLastName(e.target.value)} disabled={isSavingProfile}
                  style={{ width: '100%', padding: '10px 14px', borderRadius: 12, border: '1px solid #e4e4e7', background: '#fafafa', fontSize: 14, outline: 'none', transition: 'border-color 0.2s' }}
                  onFocus={e => e.currentTarget.style.borderColor = '#0a0a0a'} onBlur={e => e.currentTarget.style.borderColor = '#e4e4e7'}
                />
              </div>
              {profileError && <p style={{ fontSize: 13, color: '#dc2626', margin: 0, fontWeight: 500 }}>{profileError}</p>}
              
              <button onClick={handleSaveProfile} disabled={isSavingProfile} style={{
                display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 8, width: '100%',
                padding: '12px', marginTop: 8, background: profileSuccess ? '#16a34a' : '#0a0a0a', color: '#fff',
                border: 'none', borderRadius: 12, fontSize: 13, fontWeight: 700, cursor: 'pointer', transition: 'all 0.2s',
                boxShadow: profileSuccess ? '0 4px 14px rgba(22,163,74,0.25)' : '0 4px 14px rgba(0,0,0,0.15)',
              }}>
                {isSavingProfile ? <><Loader2 style={{ width: 16, height: 16, animation: 'spin 1s linear infinite' }}/> Saving...</> : 
                 profileSuccess ? <><Check style={{ width: 16, height: 16 }}/> Saved Successfully</> : 
                 <><Save style={{ width: 16, height: 16 }}/> Save Changes</>}
              </button>
            </div>
          </div>

          {/* Biometric Auth Card */}
          <div style={{ background: '#fff', borderRadius: 20, padding: 24, border: '1px solid rgba(0,0,0,0.07)', boxShadow: '0 1px 4px rgba(0,0,0,0.05)' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 16 }}>
              <div style={{ width: 40, height: 40, borderRadius: 12, background: '#f4f4f5', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                <ScanFace style={{ width: 20, height: 20, color: '#0a0a0a' }} />
              </div>
              <div>
                <h2 style={{ fontSize: 16, fontWeight: 700, color: '#0a0a0a', margin: 0 }}>Face Login</h2>
                <p style={{ fontSize: 12, color: '#a1a1aa', margin: 0 }}>Sign in securely using your face</p>
              </div>
            </div>
            
            <p style={{ fontSize: 13, color: '#52525b', marginBottom: 16, lineHeight: 1.5 }}>
              Enable Face ID to quickly log into your account without a password. We store a mathematical representation of your face, not your photos.
            </p>

            {faceError && <p style={{ fontSize: 13, color: '#dc2626', marginBottom: 12, fontWeight: 500 }}>{faceError}</p>}
            {faceSuccess && <p style={{ fontSize: 13, color: '#16a34a', marginBottom: 12, fontWeight: 500 }}>Face registered successfully!</p>}

            <button onClick={() => setIsCameraModalOpen(true)} disabled={isRegisteringFace} style={{
              display: 'flex', alignItems: 'center', justifyContent: 'center', gap: 8, width: '100%',
              padding: '12px', background: '#0a0a0a', color: '#fff',
              border: 'none', borderRadius: 12, fontSize: 13, fontWeight: 700, cursor: 'pointer', transition: 'all 0.2s',
            }}>
              {isRegisteringFace ? <><Loader2 style={{ width: 16, height: 16, animation: 'spin 1s linear infinite' }}/> Processing...</> : 
               <><ScanFace style={{ width: 16, height: 16 }}/> Set up Face Login</>}
            </button>
          </div>
        </div>

        {/* RIGHT COLUMN: Algorithm Preferences */}
        <div style={{ background: '#fff', borderRadius: 20, padding: 32, border: '1px solid rgba(0,0,0,0.07)', boxShadow: '0 1px 4px rgba(0,0,0,0.05)' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 14, marginBottom: 32 }}>
            <div style={{ width: 44, height: 44, borderRadius: 14, background: '#0a0a0a', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
              <Settings2 style={{ width: 22, height: 22, color: '#fff' }} />
            </div>
            <div>
              <h2 style={{ fontSize: 20, fontWeight: 800, color: '#0a0a0a', margin: 0 }}>Algorithm Preferences</h2>
              <p style={{ fontSize: 13, color: '#71717a', margin: '2px 0 0' }}>Teach the AI how to recommend content specifically for you.</p>
            </div>
          </div>

          {isLoadingPrefs ? (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 24 }}>
              {[1,2,3,4].map(i => (
                <div key={i} style={{ height: 60, background: '#f4f4f5', borderRadius: 16, animation: 'shimmer 1.5s ease infinite', backgroundImage: 'linear-gradient(90deg,#f4f4f5 25%,#eaeaea 50%,#f4f4f5 75%)', backgroundSize: '200% 100%' }} />
              ))}
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 32 }}>
              
              {/* Strategy Toggle */}
              <div>
                <label style={{ display: 'block', fontSize: 14, fontWeight: 700, color: '#0a0a0a', marginBottom: 4 }}>Mood Strategy</label>
                <p style={{ fontSize: 13, color: '#a1a1aa', marginBottom: 16 }}>How should the AI respond to your detected emotion?</p>
                <div style={{ display: 'flex', background: '#f4f4f5', padding: 6, borderRadius: 16 }}>
                  <button onClick={() => setStrategy('MATCHING')} style={{
                    flex: 1, padding: '12px 16px', borderRadius: 12, border: 'none', cursor: 'pointer',
                    background: strategy === 'MATCHING' ? '#fff' : 'transparent',
                    color: strategy === 'MATCHING' ? '#0a0a0a' : '#71717a',
                    fontWeight: strategy === 'MATCHING' ? 700 : 500, fontSize: 13,
                    boxShadow: strategy === 'MATCHING' ? '0 2px 8px rgba(0,0,0,0.06)' : 'none', transition: 'all 0.2s',
                  }}>
                    🎭 Emotion Matching
                  </button>
                  <button onClick={() => setStrategy('REGULATION')} style={{
                    flex: 1, padding: '12px 16px', borderRadius: 12, border: 'none', cursor: 'pointer',
                    background: strategy === 'REGULATION' ? '#fff' : 'transparent',
                    color: strategy === 'REGULATION' ? '#0a0a0a' : '#71717a',
                    fontWeight: strategy === 'REGULATION' ? 700 : 500, fontSize: 13,
                    boxShadow: strategy === 'REGULATION' ? '0 2px 8px rgba(0,0,0,0.06)' : 'none', transition: 'all 0.2s',
                  }}>
                    ⚖️ Mood Regulation
                  </button>
                </div>
              </div>

              {/* Movie Genres */}
              <div>
                <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 14, fontWeight: 700, color: '#0a0a0a', marginBottom: 12 }}>
                  <Film style={{ width: 16, height: 16, color: '#71717a' }} /> Preferred Movie Genres
                </label>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                  {MOVIE_GENRE_OPTIONS.map(g => {
                    const isSel = movieGenres.includes(g.value);
                    return (
                      <button key={g.value} onClick={() => setMovieGenres(p => isSel ? p.filter(x => x !== g.value) : [...p, g.value])} style={{
                        padding: '6px 14px', borderRadius: 999, border: `1px solid ${isSel ? '#0a0a0a' : '#e4e4e7'}`,
                        background: isSel ? '#0a0a0a' : '#fff', color: isSel ? '#fff' : '#52525b',
                        fontSize: 12, fontWeight: 600, cursor: 'pointer', transition: 'all 0.15s',
                      }} onMouseEnter={e => { if(!isSel) e.currentTarget.style.background = '#fafafa' }} onMouseLeave={e => { if(!isSel) e.currentTarget.style.background = '#fff' }}>
                        {g.label}
                      </button>
                    )
                  })}
                </div>
              </div>

              {/* Music Genres */}
              <div>
                <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 14, fontWeight: 700, color: '#0a0a0a', marginBottom: 12 }}>
                  <Music style={{ width: 16, height: 16, color: '#71717a' }} /> Preferred Music Genres
                </label>
                <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8 }}>
                  {MUSIC_GENRE_OPTIONS.map(g => {
                    const isSel = musicGenres.includes(g.value);
                    return (
                      <button key={g.value} onClick={() => setMusicGenres(p => isSel ? p.filter(x => x !== g.value) : [...p, g.value])} style={{
                        padding: '6px 14px', borderRadius: 999, border: `1px solid ${isSel ? '#0a0a0a' : '#e4e4e7'}`,
                        background: isSel ? '#0a0a0a' : '#fff', color: isSel ? '#fff' : '#52525b',
                        fontSize: 12, fontWeight: 600, cursor: 'pointer', transition: 'all 0.15s',
                      }} onMouseEnter={e => { if(!isSel) e.currentTarget.style.background = '#fafafa' }} onMouseLeave={e => { if(!isSel) e.currentTarget.style.background = '#fff' }}>
                        {g.label}
                      </button>
                    )
                  })}
                </div>
              </div>

              {/* Artists */}
              <div style={{ padding: 20, borderRadius: 16, background: '#fafafa', border: '1px solid #e4e4e7' }}>
                <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 14, fontWeight: 700, color: '#0a0a0a', marginBottom: 12 }}>
                  <Mic2 style={{ width: 16, height: 16, color: '#71717a' }} /> Favorite Artists
                </label>
                <AsyncArtistSearch selected={artists} onChange={setArtists} />
              </div>

              <div style={{ height: 1, background: 'rgba(0,0,0,0.06)' }} />

              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
                {prefsError ? (
                  <span style={{ fontSize: 13, color: '#dc2626', fontWeight: 500 }}>{prefsError}</span>
                ) : <span />}
                
                <button onClick={handleSavePrefs} disabled={isSavingPrefs} style={{
                  display: 'flex', alignItems: 'center', gap: 8, padding: '12px 28px',
                  background: prefsSuccess ? '#16a34a' : '#0a0a0a', color: '#fff', border: 'none', borderRadius: 14,
                  fontSize: 14, fontWeight: 700, cursor: 'pointer', transition: 'all 0.2s',
                  boxShadow: prefsSuccess ? '0 4px 14px rgba(22,163,74,0.25)' : '0 4px 14px rgba(0,0,0,0.15)',
                }}>
                  {isSavingPrefs ? <><Loader2 style={{ width: 16, height: 16, animation: 'spin 1s linear infinite' }}/> Saving...</> : 
                   prefsSuccess ? <><Check style={{ width: 16, height: 16 }}/> Saved</> : 
                   'Save Preferences'}
                </button>
              </div>

            </div>
          )}
        </div>

      </div>

      <style>{`@keyframes spin{to{transform:rotate(360deg)}} @keyframes shimmer{0%{background-position:200% 0}100%{background-position:-200% 0}}`}</style>
      
      <CameraModal 
        isOpen={isCameraModalOpen} 
        onClose={() => setIsCameraModalOpen(false)} 
        onCapture={handleRegisterFace}
        title="Set up Face Login"
        description="Position your face clearly in the center of the frame and ensure good lighting."
      />
    </div>
  );
}
