import WebcamCapture from '@/components/WebcamCapture';

export default function Home() {
  return (
    <div className="min-h-screen flex flex-col items-center justify-center">
      <main className="w-full max-w-4xl flex justify-center animate-fade-in-up p-4">
        <WebcamCapture />
      </main>
    </div>
  );
}
