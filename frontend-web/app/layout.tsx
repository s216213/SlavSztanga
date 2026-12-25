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
  weight: ["400", "600", "700", "800", "900"],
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
  themeColor: "#0b0d10",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="pl" className={`${inter.variable} h-full antialiased`}>
      <body className="min-h-full">
        <script
          dangerouslySetInnerHTML={{
            __html:
              "try{var t=localStorage.getItem('slavsztanga.theme');if(t)document.documentElement.dataset.theme=t;}catch(e){}",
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
