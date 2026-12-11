import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { Playground } from "./playground/Playground";
import { initRdf } from "./rdf/init";

await initRdf();

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <Playground />
  </StrictMode>,
);
