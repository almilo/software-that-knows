import { useEffect, useState } from "react";
import type { Page, Row } from "../api";
import type { Column } from "../application";
import { useAction, useRows } from "./server";

export function ListPage({ page, title }: { page: Page; title: string }) {
  const [search, setSearch] = useState("");
  const { data, error } = useRows(page, useSettled(search));
  const action = useAction();
  return (
    <>
      <title>{`${page.label} | ${title}`}</title>
      <h1>{page.label}</h1>
      {page.search && (
        <label>
          Search
          <input type="search" value={search} onChange={(event) => setSearch(event.target.value)} />
        </label>
      )}
      <Result action={action} />
      {error && <p role="alert">{error.message}</p>}
      {data?.message && <p>{data.message}</p>}
      {data && data.rows.length > 0 && (
        <div className="wide">
          <table aria-label={page.label}>
            <thead>
              <tr>
                {page.columns.map(({ field, header, type }) => (
                  <th key={field} scope="col" className={type}>
                    {header}
                  </th>
                ))}
                {page.actions.length > 0 && <td />}
              </tr>
            </thead>
            <tbody>
              {data.rows.map((row) => (
                <tr key={row.id}>
                  {page.columns.map((column) => (
                    <td key={column.field} className={column.type}>
                      {text(row, column, page.dateTimePattern)}
                    </td>
                  ))}
                  {page.actions.length > 0 && (
                    <td className="actions">
                      {page.actions.map(({ name, label }) => (
                        <button
                          key={name}
                          type="button"
                          disabled={action.isPending}
                          onClick={() => action.mutate({ action: name, target: row.id })}
                        >
                          {label}
                        </button>
                      ))}
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}

// The confirmation of the last action, or the reason why it was not possible.
function Result({ action: { data, error, reset } }: { action: ReturnType<typeof useAction> }) {
  const message = error?.message ?? data?.message;
  if (!message) return null;
  return (
    <p className="result" role={data?.outcome === "DONE" ? "status" : "alert"}>
      {message}{" "}
      <button type="button" onClick={reset}>
        OK
      </button>
    </p>
  );
}

// The value after the person stops typing for a moment.
function useSettled(value: string) {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    const timer = setTimeout(() => setSettled(value), 300);
    return () => clearTimeout(timer);
  }, [value]);
  return settled;
}

function text(row: Row, { field, type }: Column, pattern = "") {
  const value = String(row[field] ?? "");
  return type === "dateTime" && value ? formatted(value, pattern) : value;
}

// 2026-12-22T09:30:00 in a pattern such as yyyy-MM-dd HH:mm.
function formatted(value: string, pattern: string) {
  const [yyyy = "", MM = "", dd = "", HH = "", mm = "", ss = ""] = value.split(/\D/);
  const parts: Record<string, string> = { yyyy, MM, dd, HH, mm, ss };
  return pattern.replaceAll(/yyyy|MM|dd|HH|mm|ss/g, (part) => parts[part]!);
}
