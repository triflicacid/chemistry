import type { MoleculeMetadata } from "../../api/types/metadata";
import type { MoleculeId } from "../../api/types/stored";
import { Selection } from "../store";
import type { FaultState, MoleculeView } from "../view/MoleculeView";
import { FormulaView } from "../../notation/FormulaView";
import { MoleculeInspector } from "./MoleculeInspector";
import { SmilesField } from "./SmilesField";
import { SmilesText } from "../../notation/SmilesText";

/** The molecule currently shown. */
interface Shown {
  moleculeId: MoleculeId;
  card: HTMLElement;
  view: MoleculeView;
  smiles: SmilesText;
  canonical: SmilesText;
  unsubscribe: () => void;
}

/** The section below the form showing results or an error; it never disposes the views it is given. */
export class ResultsView {
  readonly element = document.createElement("section");
  private shown: Shown | null = null;
  /** The field a SMILES is being typed into, while no molecule is shown. */
  private entry: SmilesField | null = null;
  private inspector: MoleculeInspector | null = null;
  private formula: FormulaView | null = null;
  private readonly selection = new Selection();

  /** `edit` applies a typed SMILES and resolves to the refusal reason, or null. */
  constructor(private readonly edit: (smiles: string) => Promise<string | null>) {
    this.element.className = "results";
  }

  showMessage(text: string): void {
    this.show(text, "message", "p");
  }

  showError(text: string): void {
    this.show(text, "message error", "pre");
  }

  /** Shows a SMILES being entered; `problem` is why it cannot be shown, if tried. */
  showEntry(smiles: string, problem: string | null): void {
    this.reset();
    const field = new SmilesField(new SmilesText(smiles), this.edit, true);
    field.setError(problem);
    this.entry = field;
    const card = document.createElement("figure");
    card.className = "card";
    card.append(ResultsView.label("SMILES"), field.element);
    this.element.replaceChildren(card);
  }

  /** Shows a rendered molecule and its SMILES. */
  showMolecule(view: MoleculeView, moleculeId: MoleculeId, smiles: string, canonicalSmiles: string): void {
    this.reset();

    this.selection.clear();
    const unsubscribe = this.selection.subscribe(() => view.setSelection(this.selection));
    const text = new SmilesText(smiles);
    const canonical = new SmilesText(canonicalSmiles);
    const card = document.createElement("figure");
    card.className = "card";
    card.dataset.molecule = moleculeId;
    card.append(
      ResultsView.label("SMILES"),
      new SmilesField(text, this.edit).element,
      ResultsView.label("Canonical SMILES"),
      new SmilesField(canonical, this.edit).element,
      view.element,
      ResultsView.downloadButton(view, canonicalSmiles),
    );
    this.element.replaceChildren(card);
    this.shown = { moleculeId, card, view, smiles: text, canonical, unsubscribe };
  }

  /** The SMILES typed into the field, or blank if there is no field. */
  get entered(): string {
    return this.entry?.entered ?? "";
  }

  /** Marks a validation finding's atoms and bonds, or clears the marks with null. */
  setFaults(faults: FaultState | null): void {
    this.shown?.view.setFaults(faults);
  }

  /** Adds a line of text to the card being shown. */
  note(text: string): void {
    const note = document.createElement("p");
    note.className = "message";
    note.textContent = text;
    this.shown?.card.append(note);
  }

  inspect(metadata: MoleculeMetadata, moleculeId: MoleculeId): void {
    if (this.shown?.moleculeId !== moleculeId) {
      return;
    }
    this.inspector?.detach();
    this.formula?.element.remove();

    this.formula = new FormulaView(metadata.formula, metadata.fragments.length);
    this.shown.card.insertBefore(this.formula.element,     this.shown.view.element);
        this.inspector = new MoleculeInspector(this.shown.view, this.selection, this.shown.smiles, this.shown.canonical, this.formula, metadata);
  }

  private static downloadButton(view: MoleculeView, name: string): HTMLElement {
    const row = document.createElement("div");
    row.className = "download-row";
    const button = document.createElement("button");
    button.type = "button";
    button.className = "small";
    button.textContent = `Download ${view.imageExtension.toUpperCase()}`;
    button.addEventListener("click", () => {
      void view.exportImage().then((blob) => {
        const link = document.createElement("a");
        link.href = URL.createObjectURL(blob);
        link.download = `${name.replace(/[^\w.+-]+/g, "_").slice(0, 60) || "molecule"}.${view.imageExtension}`;
        link.click();
        URL.revokeObjectURL(link.href);
      }).catch((error) => console.warn("Could not download the image", error));
    });
    row.append(button);
    return row;
  }

  private static label(text: string): HTMLElement {
    const label = document.createElement("span");
    label.className = "smiles-label";
    label.textContent = text;
    return label;
  }

  private show(text: string, className: string, elementTag?: string): void {
    this.reset();
    const message = document.createElement(elementTag ?? "p");
    message.className = className;
    message.textContent = text;
    this.element.replaceChildren(message);
  }

  private reset(): void {
    this.entry = null;
    this.inspector?.detach();
    this.inspector = null;
    this.formula = null;
    if (this.shown) {
      // the caller owns the view, so clear it instead of disposing it
      this.shown.unsubscribe();
      this.shown.view.setSelection({ atoms: new Set(), bonds: new Set() });
      this.shown.view.setHighlights({ hover: null, ends: [] });
      this.shown.view.setFaults(null);
    }
    this.shown = null;
  }
}
