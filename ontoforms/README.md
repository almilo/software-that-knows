# Ontoforms

A playground to learn how to build forms from an ontology. Each lab is a short exercise: a made-up
ordinance (the spec), the knowledge model written from it (Turtle, SHACL), and the form that the
model makes. Change the model, and the form follows.

## Commands

Needs Node 24 (`.tool-versions`).

```
npm install
npm run dev     # http://localhost:3530/
npm run lint    # format check, lint and type check (vp check)
npm test        # unit tests (vp test)
npm run build   # static site in dist/
```

The toolchain is [Vite+](https://viteplus.dev/): one dependency, `vite-plus`, and one file,
`vite.config.ts`, for the dev server, the build, the tests, the linter and the formatter.
