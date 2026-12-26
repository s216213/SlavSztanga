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
    background_color: "#f6f1e7",
    theme_color: "#f6f1e7",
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
