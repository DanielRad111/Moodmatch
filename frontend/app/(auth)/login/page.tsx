'use client';

import { useState } from 'react';
import { useRouter } from 'next/navigation';
import Link from 'next/link';
import { useAuth } from '@/context/AuthContext';
import { Sparkles, ArrowRight, Loader2, ScanFace } from 'lucide-react';
import CameraModal from '@/components/CameraModal';
import { ApiError } from '@/lib/api';

type Mode = 'login' | 'register';

export default function LoginPage() {
  const router = useRouter();
  const { login, register, loginWithFace } = useAuth();

  const [mode, setMode] = useState<Mode>('login');
  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Face login
  const [isFaceModalOpen, setIsFaceModalOpen] = useState(false);
  const [isFaceLoading, setIsFaceLoading] = useState(false);

  // Form fields
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [username, setUsername] = useState('');
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');

  const handleFaceLogin = async (base64Image: string) => {
    setIsFaceLoading(true);
    setError(null);
    try {
      await loginWithFace(base64Image);
      router.push('/home');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Face not recognized. Please try again.');
    } finally {
      setIsFaceLoading(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setIsLoading(true);

    try {
      if (mode === 'login') {
        await login({ email, password });
      } else {
        await register({ email, password, username, firstName, lastName });
      }
      router.push('/home');
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message);
      } else {
        setError('An unexpected error occurred. Please try again.');
      }
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#050505] text-white flex flex-col relative overflow-hidden selection:bg-white selection:text-black font-sans">

      {/* Subtle ambient lighting */}
      <div className="absolute inset-0 z-0 pointer-events-none flex items-center justify-center">
        <div className="w-[800px] h-[600px] bg-white opacity-[0.015] rounded-full blur-[120px]" />
      </div>

      {/* Top Navigation */}
      <div className="p-8 relative z-20 flex justify-start">
        <Link href="/" className="group flex items-center gap-3 text-[13px] font-medium text-zinc-500 hover:text-white transition-colors">
          <div className="w-8 h-8 rounded-full border border-white/10 flex items-center justify-center group-hover:border-white/30 transition-colors">
            <ArrowRight className="w-3.5 h-3.5 rotate-180" />
          </div>
          Return to Home
        </Link>
      </div>

      <div className="flex-1 flex items-center justify-center p-6 relative z-10">
        <div className="w-full max-w-[460px] animate-fade-in-up">

          {/* Header */}
          <div className="flex flex-col items-center mb-12 text-center">
            <div className="w-14 h-14 rounded-lg border border-white/10 bg-white/5 flex items-center justify-center text-white mb-6 shadow-sm">
              <Sparkles className="w-6 h-6" strokeWidth={1.5} />
            </div>
            <h1 className="text-3xl font-semibold tracking-tight text-zinc-100 mb-3">
              {mode === 'login' ? 'Sign in to your account' : 'Create an account'}
            </h1>
            <p className="text-base text-zinc-400">
              {mode === 'login' ? 'Enter your details to proceed.' : 'Start your emotion-driven journey.'}
            </p>
          </div>

          {/* Form */}
          <form onSubmit={handleSubmit} className="flex flex-col gap-6">

            {mode === 'register' && (
              <div className="flex flex-col gap-6 animate-fade-in">
                <div className="flex flex-col gap-2.5">
                  <label htmlFor="username" className="text-sm font-medium text-zinc-300">Username</label>
                  <input
                    id="username" type="text" required minLength={3} maxLength={50} disabled={isLoading}
                    value={username} onChange={e => setUsername(e.target.value)}
                    className="w-full bg-transparent border border-white/20 rounded-md px-5 py-4 text-base text-white placeholder:text-zinc-600 focus:outline-none focus:border-white/50 focus:ring-1 focus:ring-white/50 transition-all disabled:opacity-50"
                  />
                </div>
                <div className="grid grid-cols-2 gap-5">
                  <div className="flex flex-col gap-2.5">
                    <label htmlFor="firstName" className="text-sm font-medium text-zinc-300">First Name</label>
                    <input
                      id="firstName" type="text" disabled={isLoading}
                      value={firstName} onChange={e => setFirstName(e.target.value)}
                      className="w-full bg-transparent border border-white/20 rounded-md px-5 py-4 text-base text-white placeholder:text-zinc-600 focus:outline-none focus:border-white/50 focus:ring-1 focus:ring-white/50 transition-all disabled:opacity-50"
                    />
                  </div>
                  <div className="flex flex-col gap-2.5">
                    <label htmlFor="lastName" className="text-sm font-medium text-zinc-300">Last Name</label>
                    <input
                      id="lastName" type="text" disabled={isLoading}
                      value={lastName} onChange={e => setLastName(e.target.value)}
                      className="w-full bg-transparent border border-white/20 rounded-md px-5 py-4 text-base text-white placeholder:text-zinc-600 focus:outline-none focus:border-white/50 focus:ring-1 focus:ring-white/50 transition-all disabled:opacity-50"
                    />
                  </div>
                </div>
              </div>
            )}

            <div className="flex flex-col gap-2.5">
              <label htmlFor="email" className="text-sm font-medium text-zinc-300">Email Address</label>
              <input
                id="email" type="email" required disabled={isLoading}
                value={email} onChange={e => setEmail(e.target.value)}
                className="w-full bg-transparent border border-white/20 rounded-md px-5 py-4 text-base text-white placeholder:text-zinc-600 focus:outline-none focus:border-white/50 focus:ring-1 focus:ring-white/50 transition-all disabled:opacity-50"
              />
            </div>

            <div className="flex flex-col gap-2.5">
              <label htmlFor="password" className="text-sm font-medium text-zinc-300">Password</label>
              <input
                id="password" type="password" required minLength={6} disabled={isLoading}
                value={password} onChange={e => setPassword(e.target.value)}
                className="w-full bg-transparent border border-white/20 rounded-md px-5 py-4 text-base text-white placeholder:text-zinc-600 focus:outline-none focus:border-white/50 focus:ring-1 focus:ring-white/50 transition-all disabled:opacity-50"
              />
            </div>

            {error && (
              <div className="mt-2 bg-red-500/10 border border-red-500/20 rounded-md p-4 animate-fade-in">
                <p className="text-sm font-medium text-red-400 text-center">{error}</p>
              </div>
            )}

            <button
              type="submit"
              disabled={isLoading || isFaceLoading}
              className="mt-6 w-full bg-white text-black font-bold text-lg rounded-md py-4 flex items-center justify-center gap-2 transition-all hover:bg-zinc-200 active:scale-[0.99] disabled:opacity-50 disabled:active:scale-100 disabled:cursor-not-allowed shadow-[0_0_15px_rgba(255,255,255,0.05)] hover:shadow-[0_0_25px_rgba(255,255,255,0.15)]"
            >
              {isLoading ? (
                <><Loader2 className="w-5 h-5 animate-spin" /> Processing</>
              ) : (
                mode === 'login' ? 'Sign In' : 'Create Account'
              )}
            </button>

            {/* Face Login – only visible on the sign-in form */}
            {mode === 'login' && (
              <>
                <div className="flex items-center gap-4">
                  <div className="flex-1 h-px bg-white/10" />
                  <span className="text-xs text-zinc-600 uppercase tracking-widest">or</span>
                  <div className="flex-1 h-px bg-white/10" />
                </div>

                <button
                  type="button"
                  disabled={isLoading || isFaceLoading}
                  onClick={() => setIsFaceModalOpen(true)}
                  className="w-full border border-white/15 rounded-md py-4 flex items-center justify-center gap-2.5 text-base font-semibold text-zinc-300 hover:border-white/30 hover:text-white hover:bg-white/5 transition-all active:scale-[0.99] disabled:opacity-50 disabled:cursor-not-allowed"
                >
                  {isFaceLoading ? (
                    <><Loader2 className="w-5 h-5 animate-spin" /> Verifying face...</>
                  ) : (
                    <><ScanFace className="w-5 h-5" /> Sign in with Face ID</>
                  )}
                </button>
              </>
            )}
          </form>

          {/* Toggle */}
          <p className="mt-10 text-center text-base text-zinc-500">
            {mode === 'login' ? "Don't have an account?" : "Already have an account?"}{' '}
            <button
              onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError(null); }}
              className="text-white hover:text-zinc-300 font-semibold transition-colors"
            >
              {mode === 'login' ? 'Sign up' : 'Sign in'}
            </button>
          </p>
        </div>
      </div>

      <CameraModal
        isOpen={isFaceModalOpen}
        onClose={() => setIsFaceModalOpen(false)}
        onCapture={handleFaceLogin}
        title="Sign in with Face ID"
        description="Look directly at the camera. Ensure good lighting for best results."
      />

      <style>{`
        @keyframes fade-in-up {
          0% { opacity: 0; transform: translateY(10px); }
          100% { opacity: 1; transform: translateY(0); }
        }
        .animate-fade-in-up {
          animation: fade-in-up 0.6s cubic-bezier(0.16, 1, 0.3, 1) forwards;
        }
        @keyframes fade-in {
          0% { opacity: 0; }
          100% { opacity: 1; }
        }
        .animate-fade-in {
          animation: fade-in 0.4s ease forwards;
        }
      `}</style>
    </div>
  );
}

