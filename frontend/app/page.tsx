'use client';

import Link from 'next/link';
import { ArrowRight, Sparkles, Smile, Video, LayoutDashboard } from 'lucide-react';

export default function LandingPage() {
  return (
    <div className="min-h-screen bg-[#0a0a0a] text-white overflow-hidden relative flex flex-col selection:bg-white selection:text-black">

      {/* Background Decorative Elements */}
      <div className="absolute inset-0 z-0 overflow-hidden pointer-events-none">
        {/* Subtle grid pattern */}
        <div className="absolute inset-0 opacity-[0.03]" style={{ backgroundImage: 'radial-gradient(#fff 1px, transparent 1px)', backgroundSize: '32px 32px' }} />

        {/* Glowing orbs */}
        <div className="absolute top-[-20%] left-[-10%] w-[50%] h-[50%] rounded-full bg-white opacity-[0.02] blur-[100px]" />
        <div className="absolute bottom-[-20%] right-[-10%] w-[60%] h-[60%] rounded-full bg-white opacity-[0.02] blur-[120px]" />
      </div>

      {/* Hero Section */}
      <main className="relative z-10 flex-1 flex flex-col items-center justify-center px-6 text-center mt-[-40px]">

        {/* Badge */}
        {/* <div className="mb-12 inline-flex items-center gap-3 px-5 py-2.5 rounded-full border border-white/10 bg-white/5 backdrop-blur-xl shadow-[0_0_30px_rgba(255,255,255,0.05)] animate-fade-in-up" style={{ animationDelay: '0.1s' }}>
          <div className="relative flex h-2.5 w-2.5">
            <span className="animate-ping absolute inline-flex h-full w-full rounded-full bg-green-400 opacity-75"></span>
            <span className="relative inline-flex rounded-full h-2.5 w-2.5 bg-green-500"></span>
          </div>
          <span className="text-xs font-bold tracking-[0.2em] text-zinc-300 uppercase">System Online • Ready to Detect</span>
        </div> */}

        {/* Headline */}
        <h1 className="text-6xl md:text-8xl lg:text-[10rem] font-black tracking-tighter leading-[0.9] max-w-6xl mx-auto animate-fade-in-up" style={{ animationDelay: '0.2s' }}>
          FEEL IT.<br />
          <span className="text-transparent bg-clip-text bg-gradient-to-r from-zinc-300 via-white to-zinc-500" style={{ textShadow: '0 0 80px rgba(255,255,255,0.2)' }}>WATCH IT.</span>
        </h1>

        {/* Subtitle
        <p className="mt-12 text-xl md:text-2xl text-zinc-400 max-w-3xl mx-auto font-medium leading-relaxed animate-fade-in-up" style={{ animationDelay: '0.3s' }}>
          MoodMatch uses advanced computer vision to read your facial expressions in real-time, instantly curating movies and music that perfectly match how you feel.
        </p> */}

        {/* Minimal Professional CTA */}
        <div className="mt-24 animate-fade-in-up flex justify-center" style={{ animationDelay: '0.1s' }}>
          <Link href="/login" className="group flex items-center justify-center p-6 transition-all duration-500 hover:scale-110 active:scale-95 rounded-full hover:bg-white/5">
            <ArrowRight className="w-16 h-16 text-zinc-500 group-hover:text-white transition-all duration-700 group-hover:translate-x-1" strokeWidth={1} />
          </Link>
        </div>

      </main>

      {/* Footer */}
      {/* <footer className="relative z-10 w-full p-8 text-center border-t border-white/10">
        <p className="text-sm text-zinc-500 font-bold tracking-widest uppercase">
          &copy; {new Date().getFullYear()} MoodMatch Emotion AI
        </p>
      </footer> */}

      <style>{`
        @keyframes fade-in-up {
          0% { opacity: 0; transform: translateY(30px) scale(0.95); filter: blur(10px); }
          100% { opacity: 1; transform: translateY(0) scale(1); filter: blur(0); }
        }
        .animate-fade-in-up {
          animation: fade-in-up 1s cubic-bezier(0.16, 1, 0.3, 1) forwards;
          opacity: 0;
        }
      `}</style>
    </div>
  );
}
