// bun run-code.ts <folder of app.ts> <out.json>
const { createApp } = await import(process.argv[2] + "/app.ts"); const cases = await Bun.file(import.meta.dir + "/cases.json").json(); const out: any[] = [];
for (const c of cases) { let app: any; const rs: any[] = []; try { app = createApp(structuredClone(c.data)); } catch (e) { out.push(c.ops.map(() => ({ crash: String(e).slice(0, 200) }))); continue; }
  for (const [name, ...a] of c.ops) { let r: any; try { const x = app[name](...a); r = "rows" in x ? { rows: x.rows.map((y: any) => Object.values(y)), message: x.message } : { done: x.done, messages: x.messages }; } catch (e) { r = { error: true, text: String(e).slice(0, 160) }; }
    r.loans = app.loans().map((l: any) => [l.bookId, l.memberId, l.borrowedAt, l.returnedAt ?? "null"].join("|")).sort(); rs.push(r); } out.push(rs); }
await Bun.write(process.argv[3], JSON.stringify(out)); console.log("cases", out.length);
