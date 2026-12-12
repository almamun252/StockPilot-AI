import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import { fileURLToPath, URL } from "node:url";
export default defineConfig({
  plugins: [react(), tailwindcss()],
  base: "/",
  resolve: { alias: { "@": fileURLToPath(new URL("./src", import.meta.url)) } },
  define: { "import.meta.env.VITE_STOCKPILOT_MOBILE": JSON.stringify("true") },
  build: {
    outDir: "../mobile-android/www",
    emptyOutDir: true,
    chunkSizeWarningLimit: 850,
  },
});
