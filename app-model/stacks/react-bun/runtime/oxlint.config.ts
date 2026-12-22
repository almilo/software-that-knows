// The lint: `bun run lint`. Cloudflare's shared rules, the same as in eligibility/ and ontoforms/, with the
// type-aware rules and the type check, without those that only restate a style this code does not use.
import cloudflare from "@cloudflare/oxlint-config";
import { defineConfig } from "oxlint";

export default defineConfig({
  extends: [cloudflare],
  env: cloudflare.env,
  ignorePatterns: [...cloudflare.ignorePatterns],
  options: { ...cloudflare.options, typeCheck: true },
  rules: {
    "func-style": ["error", "declaration"], // Named functions, not const arrow functions.
    "import/no-default-export": "error",
    "typescript/array-type": "off",
    curly: "off",
    "import/consistent-type-specifier-style": "off",
    "typescript/no-non-null-assertion": "off",
    // A row has the columns of its view: any names, known only at run time.
    "quality/no-unsafe-dictionary-type": "off",
    "quality/no-known-value-widening": "off",
    "array-callback-return": "off",
    // The errors of this code and of the database driver are classes.
    "@nkzw/no-instanceof": "off",
  },
  overrides: [
    { files: ["*.config.ts"], rules: { "import/no-default-export": "off" } },
    { files: ["src/server/main.ts", "src/server/serve.ts"], rules: { "no-console": "off" } },
    // The answers of the own server have the types of src/api.ts.
    { files: ["src/client/server.ts", "test/**"], rules: { "typescript/no-unsafe-type-assertion": "off" } },
  ],
});
