import type { Lab } from "../labs/labs";
import { selectLab } from "./use-playground";

type Props = { labs: Lab[]; lab: Lab; edited: boolean; onReset: () => void };

export function Header({ labs, lab, edited, onReset }: Props) {
  return (
    <header className="header">
      <h1>Ontoforms</h1>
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
        Reset lab
      </button>
    </header>
  );
}
