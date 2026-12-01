import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

// Portas:
//   5173 -> `npm run dev` (desenvolvimento local)
//   4173 -> `npm run preview` (build local)
//   3000 -> container Docker (nginx), definido no docker-compose.yml
// Nenhuma delas conflita com o backend (8080), pk-service (8000) ou postgres (5432).
// O backend libera CORS para todas essas origens.
export default defineConfig({
  plugins: [react()],
  server: { port: Number(process.env.VITE_PORT) || 5173, strictPort: true },
  preview: { port: 4173, strictPort: true },
});
