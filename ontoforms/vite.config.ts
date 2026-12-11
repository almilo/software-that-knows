import { defineConfig } from "vite-plus";

// One file configures the whole toolchain: dev server and build (Vite), tests (Vitest), lint (Oxlint) and
// format (Oxfmt). JSX needs no plugin: Vite compiles it to React's automatic runtime (tsconfig "jsx").
export default defineConfig({
  base: "./", // Relative URLs: the build works in any folder, for example /ontoforms/ on GitHub Pages.
  server: { port: 3530, strictPort: true },
  test: { include: ["src/**/*.test.ts"] },
  fmt: { printWidth: 120 },
  lint: {
    plugins: ["react", "typescript", "oxc", "import"],
    options: { typeAware: true, typeCheck: true },
    rules: {
      "react/rules-of-hooks": "error",
      "func-style": ["error", "declaration"], // Named functions, not const arrow functions.
      "no-var": "error",
      "prefer-const": "error",
      "import/no-default-export": "error",
    },
    overrides: [{ files: ["vite.config.ts"], rules: { "import/no-default-export": "off" } }],
  },
});
