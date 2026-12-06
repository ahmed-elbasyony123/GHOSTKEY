import type { Config } from "tailwindcss";

const config: Config = {
  content: [
    "./src/pages/**/*.{js,ts,jsx,tsx,mdx}",
    "./src/components/**/*.{js,ts,jsx,tsx,mdx}",
    "./src/app/**/*.{js,ts,jsx,tsx,mdx}",
  ],
  darkMode: ["selector", '[data-theme="dark"]'],
  theme: {
    extend: {
      colors: {
        bg: "var(--bg)",
        surface: "var(--surface)",
        "surface-variant": "var(--surface-variant)",
        "surface-elevated": "var(--surface-elevated)",
        "chat-bg": "var(--chat-bg)",
        border: "var(--border)",
        text: "var(--text)",
        muted: "var(--muted)",
        tertiary: "var(--tertiary)",
        accent: "var(--accent)",
        "accent-soft": "var(--accent-soft)",
        owly: {
          gold: "#F5A623",
          amber: "#FFB020",
          navy: "#08131E",
          steel: "#3A7BB8",
          sky: "#22B2F5",
        },
        ok: "var(--ok)",
        warn: "var(--warn)",
        danger: "var(--danger)",
      },
      fontFamily: {
        sans: ["var(--font-sans)", "system-ui", "sans-serif"],
        arabic: ["var(--font-arabic)", "var(--font-sans)", "system-ui", "sans-serif"],
        mono: ["var(--font-mono)", "ui-monospace", "monospace"],
      },
    },
  },
  plugins: [],
};

export default config;
