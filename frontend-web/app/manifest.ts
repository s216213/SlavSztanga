import type { MetadataRoute } from "next";

export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "SlavSztanga — dziennik treningowy",
    short_name: "SlavSztanga",
    description: "Dziennik treningowy dwuboju olimpijskiego CKS Slavia Ruda Śląska",
    lang: "pl",
    start_url: "/today",
    scope: "/",
    display: "standalone",
    orientation: "portrait",
    background_color: "#0b0d10",
    theme_color: "#0b0d10",
    icons: [
      { src: "/brand/icon.svg", sizes: "any", type: "image/svg+xml", purpose: "any" },
      { src: "/brand/icon.png", sizes: "1024x1024", type: "image/png", purpose: "any" },
      { src: "/brand/icon.png", sizes: "1024x1024", type: "image/png", purpose: "maskable" },
    ],
    shortcuts: [
      { name: "Plan na dziś", url: "/today" },
      { name: "Powiadomienia", url: "/notifications" },
      { name: "Zawody", url: "/events" },
    ],
  };
}
