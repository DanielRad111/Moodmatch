import type { Metadata } from 'next';
import { Inter } from 'next/font/google';
import './globals.css';
import { AuthProvider } from '@/context/AuthContext';

const inter = Inter({ subsets: ['latin'], variable: '--font-inter' });

export const metadata: Metadata = {
  title: 'MoodMatch — Emotion-Based Recommendations',
  description: 'Discover music and movies that match your mood using AI emotion recognition.',
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" suppressHydrationWarning className="scroll-smooth" data-scroll-behavior="smooth">
      <body className={`${inter.variable} font-sans antialiased bg-background text-foreground relative min-h-screen`}>
        {/* Subtle premium background pattern */}
        <div className="absolute inset-0 -z-10 h-full w-full bg-background [background:radial-gradient(125%_125%_at_50%_10%,#fff_40%,#e5e5e5_100%)] dark:[background:radial-gradient(125%_125%_at_50%_10%,#000_40%,#111_100%)] opacity-50" />
        <AuthProvider>
          {children}
        </AuthProvider>
      </body>
    </html>
  );
}
