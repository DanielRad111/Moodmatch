'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useAuth } from '@/context/AuthContext';
import { Sparkles, Home, ListVideo, History, User, LogOut, ChevronRight } from 'lucide-react';

const NAV_LINKS = [
  { href: '/home', label: 'Home', icon: Home, description: 'Detect your mood' },
  { href: '/recommendations', label: 'Recommendations', icon: ListVideo, description: 'Your curated picks' },
  { href: '/history', label: 'History', icon: History, description: 'Past sessions' },
  { href: '/profile', label: 'Profile', icon: User, description: 'Account settings' },
];

export default function Sidebar() {
  const pathname = usePathname();
  const { user, logout } = useAuth();

  const handleLogout = async () => {
    await logout();
  };

  return (
    <aside
      className="flex-none h-screen flex flex-col z-50 overflow-hidden"
      style={{ width: '280px', minWidth: '280px', maxWidth: '280px', background: '#0a0a0a' }}
    >
      {/* Logo / Brand */}
      <div className="px-6 pt-8 pb-6">
        <Link href="/home" className="flex items-center gap-3 group">
          <div
            className="w-10 h-10 rounded-xl flex items-center justify-center shrink-0 shadow-[0_0_20px_rgba(255,255,255,0.15)] group-hover:shadow-[0_0_30px_rgba(255,255,255,0.4)] transition-shadow duration-300 relative overflow-hidden"
            style={{ background: 'linear-gradient(135deg, #ffffff 0%, #d4d4d4 100%)' }}
          >
            <Sparkles className="h-5 w-5 text-black relative z-10" />
            <div className="absolute inset-0 bg-white/50 translate-y-full group-hover:translate-y-0 transition-transform duration-300 ease-out" />
          </div>
          <div>
            <span className="text-xl font-bold tracking-tight leading-none block bg-clip-text text-transparent bg-gradient-to-r from-white to-zinc-400">MoodMatch</span>
            <span className="text-zinc-500 text-[10px] font-bold tracking-widest uppercase leading-none block mt-1">
              Emotion AI
            </span>
          </div>
        </Link>
      </div>

      {/* Hairline divider */}
      <div className="mx-6 h-px mb-6" style={{ background: 'rgba(255,255,255,0.06)' }} />

      {/* Nav */}
      <nav className="flex-1 px-4 space-y-0.5 overflow-y-auto overflow-x-hidden">
        <p className="text-[10px] font-bold text-zinc-600 uppercase tracking-widest px-3 mb-3">
          Navigation
        </p>
        {NAV_LINKS.map(({ href, label, icon: Icon, description }) => {
          const isActive =
            pathname === href ||
            (href === '/recommendations' && pathname.startsWith('/recommendations'));

          return (
            <Link
              key={href}
              href={href}
              className={`flex items-center gap-3 px-3 py-3 rounded-xl transition-all duration-200 group relative overflow-hidden ${
                isActive ? 'text-black' : 'text-zinc-400 hover:text-white'
              }`}
              style={!isActive ? {} : {}}
            >
              {/* Active white background */}
              {isActive && (
                <div
                  className="absolute inset-0 rounded-xl"
                  style={{ background: 'linear-gradient(135deg, #ffffff 0%, #e8e8e8 100%)' }}
                />
              )}
              {/* Hover background for inactive */}
              {!isActive && (
                <div
                  className="absolute inset-0 rounded-xl opacity-0 group-hover:opacity-100 transition-opacity duration-200"
                  style={{ background: 'rgba(255,255,255,0.05)' }}
                />
              )}

              {/* Icon container */}
              <div
                className={`relative shrink-0 w-8 h-8 rounded-lg flex items-center justify-center transition-all duration-200`}
                style={
                  isActive
                    ? { background: 'rgba(0,0,0,0.08)' }
                    : { background: 'rgba(255,255,255,0.06)' }
                }
              >
                <Icon
                  className={`h-4 w-4 ${isActive ? 'text-black' : 'text-zinc-400 group-hover:text-white'} transition-colors`}
                />
              </div>

              {/* Label + description */}
              <div className="relative flex-1 min-w-0">
                <p
                  className={`text-sm font-semibold leading-none mb-0.5 ${
                    isActive ? 'text-black' : 'text-zinc-300 group-hover:text-white transition-colors'
                  }`}
                >
                  {label}
                </p>
                <p
                  className={`text-[10px] leading-none ${
                    isActive ? 'text-black/50' : 'text-zinc-600 group-hover:text-zinc-400 transition-colors'
                  }`}
                >
                  {description}
                </p>
              </div>

              {isActive && (
                <ChevronRight className="relative h-3.5 w-3.5 text-black/30 shrink-0" />
              )}
            </Link>
          );
        })}
      </nav>

      {/* Bottom user section */}
      <div className="p-4">
        <div className="mx-2 h-px mb-4" style={{ background: 'rgba(255,255,255,0.06)' }} />

        {/* User card */}
        <div
          className="flex items-center gap-3 px-3 py-3 rounded-xl mb-1"
          style={{ background: 'rgba(255,255,255,0.05)' }}
        >
          <div
            className="w-9 h-9 rounded-full flex items-center justify-center text-sm font-bold text-black shrink-0"
            style={{ background: 'linear-gradient(135deg, #ffffff 0%, #d4d4d4 100%)' }}
          >
            {user?.username?.charAt(0).toUpperCase() || 'U'}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-sm font-semibold text-white truncate leading-none mb-0.5">
              {user?.username}
            </p>
            <p className="text-[10px] text-zinc-500 truncate leading-none">{user?.email}</p>
          </div>
        </div>

        {/* Sign out */}
        <button
          onClick={handleLogout}
          className="flex items-center gap-3 w-full px-3 py-2.5 rounded-xl text-sm font-medium text-zinc-500 hover:text-red-400 transition-all duration-200 group"
          style={{}}
          onMouseEnter={(e) => {
            (e.currentTarget as HTMLButtonElement).style.background = 'rgba(239,68,68,0.08)';
          }}
          onMouseLeave={(e) => {
            (e.currentTarget as HTMLButtonElement).style.background = '';
          }}
        >
          <LogOut className="h-4 w-4 shrink-0" />
          <span>Sign out</span>
        </button>
      </div>
    </aside>
  );
}
