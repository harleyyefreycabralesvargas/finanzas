import type { Config } from "tailwindcss";
const config: Config = {
  content: ["./app/**/*.{ts,tsx}", "./components/**/*.{ts,tsx}"],
  theme: {
    extend: {
      // Identidad propia del panel: paleta, tipografía y esquinas más cerradas que las de Tailwind.
      colors: {
        slate: { "50": "#F4F6F2", "100": "#E7ECE4", "200": "#D3DACF", "300": "#B5BFB1", "400": "#8E9A8B", "500": "#6C796A", "600": "#515D50", "700": "#3B463C", "800": "#283129", "900": "#1A211B", "950": "#0F1511" },
        emerald: { "300": "#8AD7A8", "400": "#5FC08A", "500": "#3FA46D", "600": "#2D8556", "700": "#236843" },
        indigo: { "300": "#E3C779", "400": "#D2AE4A", "500": "#B8912C", "600": "#977320", "700": "#765919" },
      },
      fontFamily: { sans: ['"Public Sans"', "ui-sans-serif", "system-ui", "sans-serif"] },
      borderRadius: { lg: "0.5rem", xl: "0.625rem", "2xl": "0.75rem" },
    },
  },
  plugins: [],
};
export default config;
