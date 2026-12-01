import type {ChemistryStatus} from "../chemistry/useChemistry";
import {CalculationModel} from "./CalculationModel";
import {CameraModel} from "./CameraModel";
import {DebugModel} from "./DebugModel";
import {FocusModel} from "./FocusModel";
import {HoverModel} from "./HoverModel";
import {HydrogenBondModel} from "./HydrogenBondModel";
import {MoleculeNumbersModel} from "./MoleculeNumbersModel";
import {OrbitalModel} from "./OrbitalModel";
import {PropertiesModel} from "./PropertiesModel";
import {RenderModel} from "./RenderModel";
import {RevealModel} from "./RevealModel";
import type {StateIndex} from "../geometry/StateIndex";
import {SelectionModel} from "./SelectionModel";
import {ToolModel} from "./ToolModel";

/** Whether a viewport click picks the atom or bond itself, or its whole molecule. */
export type PickScope = "item" | "molecule";

/** The state shared between surfaces. */
export interface Models {
  selection: SelectionModel;
  hover: HoverModel;
  tools: ToolModel;
  camera: CameraModel;
  focus: FocusModel;
  reveal: RevealModel;
  render: RenderModel;
  properties: PropertiesModel;
  debug: DebugModel;
  hydrogenBond: HydrogenBondModel;
  numbers: MoleculeNumbersModel;
  orbital: OrbitalModel;
  calculation: CalculationModel;
  /** Null until a session opens. */
  index: StateIndex | null;
  chemistry: ChemistryStatus;
}

/** Makes the models a workspace needs, in their initial state. */
export function createModels(): Pick<Models, "selection" | "hover" | "tools" | "camera" | "focus" | "reveal" | "render" | "properties" | "debug" | "hydrogenBond" | "numbers" | "orbital" | "calculation"> {
  return {
    selection: new SelectionModel(),
    hover: new HoverModel(),
    tools: new ToolModel(),
    camera: new CameraModel(),
    focus: new FocusModel(),
    reveal: new RevealModel(),
    render: new RenderModel(),
    properties: new PropertiesModel(),
    debug: new DebugModel(),
    hydrogenBond: new HydrogenBondModel(),
    numbers: new MoleculeNumbersModel(),
    orbital: new OrbitalModel(),
    calculation: new CalculationModel(),
  };
}
