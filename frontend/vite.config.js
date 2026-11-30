import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// O backend (Spring Boot) libera CORS para http://localhost:5173 e :3000.
export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true },
});
