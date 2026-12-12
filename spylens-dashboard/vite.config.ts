import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Le port 5173 est autorisé côté backend (spylens.cors.allowed-origins)
export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true },
  preview: { port: 4173, strictPort: true },
});
