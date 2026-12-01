"use client";

import { AuthCard } from "@/components/AuthCard";
import { Header } from "@/components/Header";
import { useAuth } from "@/components/AuthProvider";
import { Gallery } from "@/components/Gallery";
import { GalleryProvider } from "@/components/GalleryProvider";

export default function Home() {
  const { status } = useAuth();

  if (status === "booting") {
    return (
      <main
        role="status"
        className="flex min-h-dvh flex-1 items-center justify-center text-sm text-zinc-500 dark:text-zinc-400"
      >
        正在打开你的图库…
      </main>
    );
  }

  if (status === "anonymous") {
    return <AuthCard />;
  }

  return (
    <>
      <Header />
      <GalleryProvider>
        <Gallery />
      </GalleryProvider>
    </>
  );
}
