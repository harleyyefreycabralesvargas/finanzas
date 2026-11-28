import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { VitePWA } from "vite-plugin-pwa";

// App 100% local: el service worker guarda la app para usarla sin internet. No hay servidor de datos.
export default defineConfig({
  plugins: [
    react(),
    VitePWA({
      registerType: "autoUpdate",
      includeAssets: ["logo.svg", "apple-touch-icon.png"],
      manifest: {
        name: "Mis Finanzas",
        short_name: "Finanzas",
        description: "Control de gastos de tus bancos. Tus datos se quedan en tu dispositivo.",
        lang: "es-CO",
        start_url: "/",
        display: "standalone",
        background_color: "#0d1512",
        theme_color: "#7C3AED",
        icons: [
          { src: "icon-192.png", sizes: "192x192", type: "image/png" },
          { src: "icon-512.png", sizes: "512x512", type: "image/png" },
          { src: "icon-maskable-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
        ],
      },
    }),
  ],
});
