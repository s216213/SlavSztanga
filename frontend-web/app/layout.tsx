import type { Metadata } from "next";
import { Outfit } from "next/font/google";
import { SessionProvider } from "@/lib/session";
import { t } from "@/lib/i18n/pl";
import "./globals.css";

const outfit = Outfit({
  variable: "--font-outfit",
  subsets: ["latin", "latin-ext"],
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
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="pl" className={`${outfit.variable} h-full antialiased`}>
      <body className="min-h-full">
        <SessionProvider>{children}</SessionProvider>
      </body>
    </html>
  );
}
