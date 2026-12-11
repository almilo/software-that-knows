// The browser build of Oxigraph must load its WebAssembly before the first store. The Node build (tests) needs
// nothing: it loads itself.
import init from "oxigraph/web.js";
import wasm from "oxigraph/web_bg.wasm?url";

export async function initRdf() {
  await init({ module_or_path: wasm });
}
