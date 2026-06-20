'use client';

import { useState, useRef, useEffect, useCallback } from 'react';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { useAuth } from '@/context/AuthContext';
import {
  Sparkles,
  Home,
  ListVideo,
  History,
  LogOut,
  Settings,
  Menu,
  X,
  ChevronDown,
} from 'lucide-react';
import type { FC } from 'react';

// ─── Types ────────────────────────────────────────────────────────────────────

interface NavLinkItem {
  href: string;
  label: string;
  icon: FC<{ className?: string }>;
  matchPrefix?: boolean;
}

// ─── Data ─────────────────────────────────────────────────────────────────────

const NAV_LINKS: NavLinkItem[] = [
  { href: '/home',            label: 'Detect',          icon: Home },
  { href: '/recommendations', label: 'Recommendations', icon: ListVideo, matchPrefix: true },
  { href: '/history',         label: 'History',         icon: History },
];

// ─── Helpers ──────────────────────────────────────────────────────────────────

function isActive(pathname: string, link: NavLinkItem): boolean {
  return link.matchPrefix
    ? pathname.startsWith(link.href)
    : pathname === link.href;
}

// ─── Hook: Smart-Sticky scroll direction ──────────────────────────────────────

/**
 * Watches the [data-scroll-region] element for scroll events.
 * Returns 'down' when the user scrolls down, 'up' when scrolling up.
 * Uses rAF + a passive listener to stay off the main thread.
 */
function useScrollDirection() {
  const [dir, setDir] = useState<'up' | 'down'>('up');
  const lastY = useRef(0);

  useEffect(() => {
    const el = document.querySelector('[data-scroll-region]');
    if (!el) return;

    let ticking = false;
    const onScroll = () => {
      if (ticking) return;
      ticking = true;
      requestAnimationFrame(() => {
        const y = (el as HTMLElement).scrollTop;
        if (Math.abs(y - lastY.current) > 8) {
          setDir(y > lastY.current ? 'down' : 'up');
        }
        lastY.current = y;
        ticking = false;
      });
    };

    el.addEventListener('scroll', onScroll, { passive: true });
    return () => el.removeEventListener('scroll', onScroll);
  }, []);

  return dir;
}

// ─── Sub-component: Desktop nav links ─────────────────────────────────────────

function DesktopNav({ links, pathname }: { links: NavLinkItem[]; pathname: string }) {
  return (
    <nav
      aria-label="Main navigation"
      className="hidden md:flex items-stretch h-full gap-3"
    >
      {links.map((link) => {
        const active = isActive(pathname, link);
        return (
          <Link
            key={link.href}
            href={link.href}
            aria-current={active ? 'page' : undefined}
            className={[
              // Full-height clickable area with generous horizontal padding
              'relative flex items-center px-5 h-full',
              'text-[14px] font-medium tracking-wide select-none',
              'transition-colors duration-200 ease-out',
              // Focus ring for keyboard users
              'focus-visible:outline-none focus-visible:ring-2',
              'focus-visible:ring-white/30 focus-visible:ring-inset',
              // Colour states
              active
                ? 'text-white'
                : 'text-zinc-400 hover:text-white',
            ].join(' ')}
          >
            {link.label}

            {/* Sleek bottom-border active indicator */}
            <span
              aria-hidden="true"
              className={[
                'absolute bottom-0 left-5 right-5 h-[2px] rounded-full',
                'bg-white',
                'transition-all duration-300 ease-[cubic-bezier(0.16,1,0.3,1)]',
                active ? 'opacity-100 scale-x-100' : 'opacity-0 scale-x-0',
              ].join(' ')}
              style={{ transformOrigin: 'left' }}
            />
          </Link>
        );
      })}
    </nav>
  );
}

// ─── Sub-component: User dropdown ─────────────────────────────────────────────

function UserMenu({
  user,
  onLogout,
}: {
  user: {
    username: string;
    firstName: string | null;
    lastName: string | null;
    email: string;
  } | null;
  onLogout: () => void;
}) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const firstItemRef = useRef<HTMLAnchorElement>(null);

  // Close on outside click
  useEffect(() => {
    if (!open) return;
    const handler = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', handler);
    return () => document.removeEventListener('mousedown', handler);
  }, [open]);

  // Close on Escape
  useEffect(() => {
    if (!open) return;
    const handler = (e: KeyboardEvent) => { if (e.key === 'Escape') setOpen(false); };
    document.addEventListener('keydown', handler);
    return () => document.removeEventListener('keydown', handler);
  }, [open]);

  // Focus first item when opened
  useEffect(() => {
    if (open) firstItemRef.current?.focus();
  }, [open]);

  const initial = user?.username?.charAt(0).toUpperCase() ?? 'U';
  // Show username — clean, unambiguous, standard application look
  const displayName = user?.username ?? 'User';

  return (
    <div className="relative flex items-center h-full" ref={ref}>
      {/* Avatar trigger */}
      <button
        onClick={() => setOpen((o) => !o)}
        aria-expanded={open}
        aria-haspopup="menu"
        aria-label="Open user menu"
        className={[
          'flex items-center gap-2.5 px-3 py-1.5 rounded-lg',
          'border border-white/10',
          'bg-white/5 hover:bg-white/10',
          'transition-all duration-200 cursor-pointer select-none',
          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/30',
        ].join(' ')}
      >
        {/* Avatar circle */}
        <span className="flex items-center justify-center w-7 h-7 rounded-full bg-white text-zinc-900 text-xs font-bold shrink-0">
          {initial}
        </span>
        <span className="hidden lg:block text-[13px] font-medium text-zinc-200 max-w-[120px] truncate">
          {displayName}
        </span>
        <ChevronDown
          className={[
            'hidden lg:block w-3.5 h-3.5 text-zinc-500',
            'transition-transform duration-200',
            open ? 'rotate-180' : 'rotate-0',
          ].join(' ')}
        />
      </button>

      {/* Dropdown panel */}
      <div
        role="menu"
        aria-hidden={!open}
        className={[
          'absolute top-[calc(100%+10px)] right-0 w-60 z-50',
          // Subtle dark glassmorphism on dark bg
          'bg-[#111113] border border-white/10 rounded-xl',
          'shadow-[0_20px_60px_-10px_rgba(0,0,0,0.7)]',
          'overflow-hidden origin-top-right',
          'transition-all duration-200 ease-[cubic-bezier(0.16,1,0.3,1)]',
          open
            ? 'opacity-100 scale-100 translate-y-0 pointer-events-auto'
            : 'opacity-0 scale-[0.96] -translate-y-2 pointer-events-none',
        ].join(' ')}
      >
        {/* User identity */}
        <div className="px-4 py-3.5 border-b border-white/[0.07]">
          <p className="text-[13px] font-semibold text-white truncate">{displayName}</p>
          <p className="text-[11px] text-zinc-500 truncate mt-0.5">{user?.email}</p>
        </div>

        {/* Menu items */}
        <div className="p-1.5 flex flex-col gap-0.5">
          <Link
            ref={firstItemRef}
            href="/profile"
            role="menuitem"
            tabIndex={open ? 0 : -1}
            onClick={() => setOpen(false)}
            className={[
              'flex items-center gap-3 px-3.5 py-2.5 rounded-lg',
              'text-[13px] font-medium text-zinc-400',
              'hover:text-white hover:bg-white/[0.06]',
              'focus-visible:outline-none focus-visible:text-white focus-visible:bg-white/[0.06]',
              'transition-all duration-150',
            ].join(' ')}
          >
            <Settings className="w-4 h-4 text-zinc-500 shrink-0" />
            Settings
          </Link>

          <button
            role="menuitem"
            tabIndex={open ? 0 : -1}
            onClick={() => { setOpen(false); onLogout(); }}
            className={[
              'flex items-center gap-3 px-3.5 py-2.5 rounded-lg w-full text-left',
              'text-[13px] font-medium text-zinc-400',
              'hover:text-red-400 hover:bg-red-500/[0.08]',
              'focus-visible:outline-none focus-visible:text-red-400 focus-visible:bg-red-500/[0.08]',
              'transition-all duration-150',
            ].join(' ')}
          >
            <LogOut className="w-4 h-4 text-zinc-500 shrink-0" />
            Sign out
          </button>
        </div>
      </div>
    </div>
  );
}

// ─── Sub-component: Mobile full-screen drawer ─────────────────────────────────

function MobileDrawer({
  open,
  onClose,
  links,
  pathname,
  user,
  onLogout,
}: {
  open: boolean;
  onClose: () => void;
  links: NavLinkItem[];
  pathname: string;
  user: {
    username: string;
    firstName: string | null;
    lastName: string | null;
    email: string;
  } | null;
  onLogout: () => void;
}) {
  // Lock body scroll
  useEffect(() => {
    document.body.style.overflow = open ? 'hidden' : '';
    return () => { document.body.style.overflow = ''; };
  }, [open]);

  // Close on Escape
  useEffect(() => {
    if (!open) return;
    const h = (e: KeyboardEvent) => { if (e.key === 'Escape') onClose(); };
    document.addEventListener('keydown', h);
    return () => document.removeEventListener('keydown', h);
  }, [open, onClose]);

  const initial = user?.username?.charAt(0).toUpperCase() ?? 'U';
  // Show username — matches desktop dropdown
  const displayName = user?.username ?? 'User';

  return (
    <>
      {/* Scrim */}
      <div
        aria-hidden="true"
        onClick={onClose}
        className={[
          'fixed inset-0 z-[60] bg-black/50 backdrop-blur-sm md:hidden',
          'transition-opacity duration-300',
          open ? 'opacity-100 pointer-events-auto' : 'opacity-0 pointer-events-none',
        ].join(' ')}
      />

      {/* Drawer */}
      <aside
        role="dialog"
        aria-modal="true"
        aria-label="Navigation menu"
        className={[
          'fixed top-0 right-0 bottom-0 z-[70] w-[300px] md:hidden',
          'bg-[#0d0d0d] border-l border-white/[0.07]',
          'shadow-[-16px_0_60px_-12px_rgba(0,0,0,0.8)]',
          'flex flex-col',
          'transition-transform duration-300 ease-[cubic-bezier(0.16,1,0.3,1)]',
          open ? 'translate-x-0' : 'translate-x-full',
        ].join(' ')}
      >
        {/* Drawer header */}
        <div className="flex items-center justify-between px-6 h-[72px] border-b border-white/[0.07] shrink-0">
          <div className="flex items-center gap-2.5">
            <div className="w-7 h-7 bg-white rounded-lg flex items-center justify-center shrink-0">
              <Sparkles className="w-3.5 h-3.5 text-zinc-900" />
            </div>
            <span className="text-[15px] font-bold text-white tracking-tight">MoodMatch</span>
          </div>
          <button
            onClick={onClose}
            aria-label="Close menu"
            className={[
              'flex items-center justify-center w-9 h-9 rounded-lg',
              'text-zinc-500 hover:text-white hover:bg-white/[0.06]',
              'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/30',
              'transition-colors duration-150',
            ].join(' ')}
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Drawer links */}
        <nav
          aria-label="Mobile navigation"
          className="flex-1 overflow-y-auto px-3 py-4"
        >
          <ul className="space-y-1" role="list">
            {links.map((link) => {
              const active = isActive(pathname, link);
              const Icon = link.icon;
              return (
                <li key={link.href}>
                  <Link
                    href={link.href}
                    onClick={onClose}
                    aria-current={active ? 'page' : undefined}
                    className={[
                      'flex items-center gap-4 px-4 py-3.5 rounded-xl',
                      'text-[14px] font-medium tracking-wide',
                      'transition-all duration-150',
                      'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/30',
                      active
                        ? 'text-white bg-white/[0.08] border border-white/[0.08]'
                        : 'text-zinc-400 hover:text-white hover:bg-white/[0.04]',
                    ].join(' ')}
                  >
                    <Icon
                      className={`w-5 h-5 shrink-0 ${active ? 'text-white' : 'text-zinc-600'}`}
                    />
                    {link.label}

                    {/* Active dot */}
                    {active && (
                      <span
                        aria-hidden="true"
                        className="ml-auto w-1.5 h-1.5 rounded-full bg-white"
                      />
                    )}
                  </Link>
                </li>
              );
            })}
          </ul>
        </nav>

        {/* Drawer footer: user identity + actions */}
        <div className="border-t border-white/[0.07] p-4 shrink-0 space-y-3">
          <div className="flex items-center gap-3 px-1">
            <div className="w-9 h-9 rounded-full bg-white text-zinc-900 flex items-center justify-center text-sm font-bold shrink-0">
              {initial}
            </div>
            <div className="min-w-0">
              <p className="text-[13px] font-semibold text-white truncate">{displayName}</p>
              <p className="text-[11px] text-zinc-500 truncate">{user?.email}</p>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-2">
            <Link
              href="/profile"
              onClick={onClose}
              className={[
                'flex items-center justify-center gap-2 py-2.5 rounded-lg',
                'text-[12px] font-semibold text-zinc-300',
                'bg-white/[0.05] border border-white/[0.08]',
                'hover:bg-white/[0.09] hover:text-white',
                'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/30',
                'transition-all duration-150',
              ].join(' ')}
            >
              <Settings className="w-3.5 h-3.5" />
              Settings
            </Link>
            <button
              onClick={() => { onClose(); onLogout(); }}
              className={[
                'flex items-center justify-center gap-2 py-2.5 rounded-lg',
                'text-[12px] font-semibold text-red-400',
                'bg-red-500/[0.07] border border-red-500/[0.12]',
                'hover:bg-red-500/[0.14] hover:text-red-300',
                'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-red-400/30',
                'transition-all duration-150',
              ].join(' ')}
            >
              <LogOut className="w-3.5 h-3.5" />
              Sign out
            </button>
          </div>
        </div>
      </aside>
    </>
  );
}

// ─── Main Navbar ──────────────────────────────────────────────────────────────

export default function Navbar() {
  const pathname = usePathname();
  const { user, logout } = useAuth();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const scrollDir = useScrollDirection();

  const handleLogout = useCallback(async () => {
    await logout();
  }, [logout]);

  // Hide navbar on scroll-down; reveal on scroll-up
  const hidden = scrollDir === 'down';

  return (
    <header
      aria-label="Site header"
      style={{ height: 72 }}
      className={[
        // Solid dark enterprise background
        'w-full shrink-0 z-50',
        'bg-[#0a0a0a] border-b border-white/[0.06]',
        // Smooth smart-sticky slide
        'transition-transform duration-300 ease-[cubic-bezier(0.16,1,0.3,1)]',
        hidden ? '-translate-y-full' : 'translate-y-0',
      ].join(' ')}
    >
      <div className="max-w-[1900px] mx-auto px-8 md:px-14 lg:px-20 h-full flex items-center justify-between gap-8">

        {/* ── Brand ──────────────────────────────────────────────────────────── */}
        <Link
          href="/home"
          aria-label="MoodMatch — Home"
          style={{ marginLeft: 12 }}
          className={[
            'flex items-center gap-2.5 shrink-0 rounded-lg',
            'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/30',
          ].join(' ')}
        >
          <div className="w-8 h-8 bg-white rounded-lg flex items-center justify-center shrink-0">
            <Sparkles className="h-4 w-4 text-zinc-900" />
          </div>
          <span className="text-[16px] font-bold tracking-tight text-white select-none">
            MoodMatch
          </span>
        </Link>

        {/* ── Desktop navigation (centred, full-height links) ─────────────── */}
        <DesktopNav links={NAV_LINKS} pathname={pathname} />

        {/* ── Right: user menu + mobile toggle ───────────────────────────── */}
        <div className="flex items-center gap-3 shrink-0">
          {/* Desktop user dropdown */}
          <div className="hidden md:block">
            <UserMenu user={user} onLogout={handleLogout} />
          </div>

          {/* Mobile hamburger */}
          <button
            onClick={() => setDrawerOpen(true)}
            aria-label="Open navigation menu"
            className={[
              'md:hidden flex items-center justify-center w-10 h-10 rounded-lg',
              'text-zinc-400 hover:text-white hover:bg-white/[0.06]',
              'border border-white/[0.08]',
              'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white/30',
              'transition-all duration-150',
            ].join(' ')}
          >
            <Menu className="w-5 h-5" />
          </button>
        </div>
      </div>

      {/* ── Mobile drawer (portaled inside header for z-index stacking) ───── */}
      <MobileDrawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        links={NAV_LINKS}
        pathname={pathname}
        user={user}
        onLogout={handleLogout}
      />
    </header>
  );
}
