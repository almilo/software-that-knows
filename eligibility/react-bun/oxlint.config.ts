// The lint: `bun run lint`. Cloudflare's shared rules (https://github.com/cloudflare/oxlint-config), the same as
// ontoforms/ uses, with the type-aware rules and the type check, without those that only restate a style this code
// does not use.
import cloudflare from "@cloudflare/oxlint-config";
import { defineConfig } from "oxlint";

export default defineConfig({
  extends: [cloudflare],
  env: cloudflare.env,
  ignorePatterns: [...cloudflare.ignorePatterns, "dist/**"],
  options: { ...cloudflare.options, typeCheck: true },
  rules: {
    "func-style": ["error", "declaration"], // Named functions, not const arrow functions.
    "import/no-default-export": "error",

    // Style the code does not follow: `T[]`, `if (x) return y;`, `import { type T }`.
    "typescript/array-type": "off",
    curly: "off",
    "import/consistent-type-specifier-style": "off",
    // With noUncheckedIndexedAccess, `!` marks a lookup that cannot miss, like a step that the wizard is on.
    "typescript/no-non-null-assertion": "off",
    // Answers are `Record<string, unknown>`: a form can hold any value until it is checked.
    "quality/no-unsafe-dictionary-type": "off",
    // Mostly asks for `satisfies` where an annotation is needed to look a value up by key.
    "quality/no-known-value-widening": "off",
    // TypeScript already checks that a switch over a union returns in every case.
    "array-callback-return": "off",
  },
  overrides: [
    // Config files export their config by default.
    { files: ["oxlint.config.ts"], rules: { "import/no-default-export": "off" } },
    // The command-line scripts report what they did.
    { files: ["build.ts", "dev.ts", "generator/**"], rules: { "no-console": "off" } },
    // The tests and the scripts read the JSON files and modules that the generator writes, which are `any` or wider
    // than they are: a wrong type fails them at once. The app's own code (app/, core/) checks instead.
    {
      files: ["**/*.test.ts", "build.ts", "dev.ts", "generator/**"],
      rules: {
        "typescript/no-unsafe-type-assertion": "off",
        "typescript/no-unsafe-assignment": "off",
        "typescript/no-unsafe-member-access": "off",
        "typescript/no-unsafe-argument": "off",
      },
    },
    // Bun waits for an async describe() before it runs the tests.
    { files: ["**/*.test.ts"], rules: { "typescript/no-misused-promises": "off" } },
  ],
});
