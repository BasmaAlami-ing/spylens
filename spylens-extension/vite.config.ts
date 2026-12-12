import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { resolve } from "path";
import { copyFileSync, mkdirSync, existsSync } from "fs";

// Plugin qui copie manifest.json et les icônes après chaque build
function copyExtensionFiles() {
  return {
    name: "copy-extension-files",
    closeBundle() {
      // manifest.json
      copyFileSync("manifest.json", "dist/manifest.json");

      // icônes (si elles existent dans public/icons)
      const iconSrc = resolve(__dirname, "public/icons");
      const iconDst = resolve(__dirname, "dist/icons");
      if (existsSync(iconSrc)) {
        mkdirSync(iconDst, { recursive: true });
        for (const size of [16, 48, 128]) {
          const f = `icon${size}.png`;
          if (existsSync(`${iconSrc}/${f}`)) {
            copyFileSync(`${iconSrc}/${f}`, `${iconDst}/${f}`);
          }
        }
      }
    },
  };
}

export default defineConfig({
  plugins: [react(), copyExtensionFiles()],
  build: {
    outDir: "dist",
    emptyOutDir: true,
    rollupOptions: {
      input: {
        panel: resolve(__dirname, "src/panel/index.html"),
        background: resolve(__dirname, "src/background.ts"),
        content: resolve(__dirname, "src/content.ts"),
      },
      output: {
        entryFileNames: "[name].js",
        chunkFileNames: "chunks/[name]-[hash].js",
        assetFileNames: "assets/[name]-[hash][extname]",
      },
    },
  },
});
