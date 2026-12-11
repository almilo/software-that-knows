import type { Lab } from "../labs/labs";
import { selectLab } from "./use-playground";

type Props = { labs: Lab[]; lab: Lab; edited: boolean; onReset: () => void };

export function Header({ labs, lab, edited, onReset }: Props) {
  return (
    <header className="header">
      <h1 className="brand">
        <span className="brand-mark" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round">
            <circle cx="6" cy="6" r="2.5" />
            <circle cx="18" cy="12" r="2.5" />
            <circle cx="6" cy="18" r="2.5" />
            <path d="M8.3 7.2 15.7 10.8M8.3 16.8l7.4-3.6" />
          </svg>
        </span>
        Ontoforms
      </h1>
      <span className="header-divider" aria-hidden="true" />
      <nav aria-label="Labs">
        <ol className="labs">
          {labs.map((each, index) => (
            <li key={each.id}>
              <button
                type="button"
                aria-current={each.id === lab.id ? "page" : undefined}
                onClick={() => selectLab(each.id)}
              >
                <span className="lab-number">{index + 1}</span> {each.title}
              </button>
            </li>
          ))}
        </ol>
      </nav>
      <button type="button" className="reset" disabled={!edited} onClick={onReset}>
        <svg
          className="icon"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
          aria-hidden="true"
        >
          <path d="M3 12a9 9 0 1 0 3-6.7L3 8" />
          <path d="M3 3v5h5" />
        </svg>
        Reset lab
      </button>
    </header>
  );
}
