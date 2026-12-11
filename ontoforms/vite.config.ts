import cloudflare from "@cloudflare/oxlint-config/vite-plus";
import { defineConfig } from "vite-plus";

// One file configures the whole toolchain: dev server and build (Vite), tests (Vitest), lint (Oxlint) and
// format (Oxfmt). JSX needs no plugin: Vite compiles it to React's automatic runtime (tsconfig "jsx").
export default defineConfig({
  base: "./", // Relative URLs: the build works in any folder, for example /ontoforms/ on GitHub Pages.
  server: { port: 3530, strictPort: true },
  test: { include: ["src/**/*.test.ts"] },
  fmt: { printWidth: 120 },
  // Cloudflare's shared rules (https://github.com/cloudflare/oxlint-config), without those that only restate a
  // style this code does not use, and the type check.
  lint: {
    extends: [cloudflare],
    env: cloudflare.env,
    ignorePatterns: cloudflare.ignorePatterns,
    options: { ...cloudflare.options, typeCheck: true },
    rules: {
      "func-style": ["error", "declaration"], // Named functions, not const arrow functions.
      "import/no-default-export": "error",

      // Style the code does not follow: `T[]`, `if (x) return y;`, `import { type T }`.
      "typescript/array-type": "off",
      curly: "off",
      "import/consistent-type-specifier-style": "off",
      // With noUncheckedIndexedAccess, `!` marks a lookup that cannot miss, like a regex group after a match.
      "typescript/no-non-null-assertion": "off",
      // Answers are `Record<string, unknown>`: a form can hold any value until it is checked.
      "quality/no-unsafe-dictionary-type": "off",
      // Mostly asks for `satisfies` where an annotation is needed to look a value up by key.
      "quality/no-known-value-widening": "off",
      // TypeScript already checks that a switch over a union returns in every case.
      "array-callback-return": "off",
    },
    overrides: [{ files: ["vite.config.ts"], rules: { "import/no-default-export": "off" } }],
  },
});
