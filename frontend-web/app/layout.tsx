import type { Metadata, Viewport } from "next";
import { Inter } from "next/font/google";
import { FeedbackProvider } from "@/components/feedback";
import { SessionProvider } from "@/lib/session";
import { FlagsProvider } from "@/lib/flags-context";
import { ServiceWorkerRegister } from "@/components/pwa";
import { t } from "@/lib/i18n/pl";
import "./globals.css";

const inter = Inter({
  variable: "--font-inter",
  subsets: ["latin", "latin-ext"],
  weight: ["400", "500", "600", "700", "800", "900"],
});

export const metadata: Metadata = {
  title: t.app,
  description: "Dziennik treningowy dwuboju olimpijskiego",
  robots: { index: false, follow: false },
  icons: {
    icon: [{ url: "/brand/icon.png", type: "image/png" }],
    apple: [{ url: "/apple-icon.png", type: "image/png" }],
  },
  applicationName: t.app,
  manifest: "/manifest.webmanifest",
  appleWebApp: { capable: true, title: t.app, statusBarStyle: "black-translucent" },
};

export const viewport: Viewport = {
  themeColor: [
    { media: "(prefers-color-scheme: light)", color: "#f4eee1" },
    { media: "(prefers-color-scheme: dark)", color: "#131110" },
  ],
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="pl" className={`${inter.variable} h-full antialiased`} suppressHydrationWarning>
      <body className="min-h-full">
        <a href="#tresc" className="sr-only focus:not-sr-only focus:absolute focus:top-4 focus:left-4 focus:z-[100] focus:inline-flex focus:min-h-12 focus:items-center focus:rounded-full focus:bg-accent focus:px-6 focus:font-bold focus:text-on-accent focus:shadow-[var(--shadow-accent)]">
          Przejdź do treści
        </a>
        <script
          dangerouslySetInnerHTML={{
            __html:
              "try{var t=localStorage.getItem('slavsztanga.theme');document.documentElement.dataset.theme=t==='dark'||(t==='system'&&matchMedia('(prefers-color-scheme: dark)').matches)?'dark':'light';var a=localStorage.getItem('slavsztanga.accent');document.documentElement.dataset.accent=['lime','blue','violet'].includes(a)?a:'red';}catch(e){document.documentElement.dataset.theme='light';}",
          }}
        />
        <ServiceWorkerRegister />
        <FlagsProvider>
          <SessionProvider>
            <FeedbackProvider>{children}</FeedbackProvider>
          </SessionProvider>
        </FlagsProvider>
      </body>
    </html>
  );
}
