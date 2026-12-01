import {Mesh, MeshStandardMaterial} from "three";
import type {Vec3} from "../../api/types/structure";
import type {Style} from "../../render/bonds";
import {type Finish, roughnessOf} from "../../render/finish";
import {Primitives} from "../../render/primitives";
import {Stage} from "../../render/stage";
import type {GridKind, GridPlaneChoice} from "./grid";
import {CameraHud} from "./hud/CameraHud";
import {HUD_CENTRE, HUD_MARGIN, HUD_SIZE} from "./hud/constants";
import {RollRing} from "./hud/rollRing";
import {Triad} from "./hud/triad";
import {BondHandleController} from "./handles/BondHandleController";
import {MoleculeHandleController} from "./handles/MoleculeHandleController";
import {CameraRig} from "./camera/CameraRig";
import {CameraFly} from "./camera/CameraFly";
import {CameraLock} from "./camera/CameraLock";
import {CameraHudInteraction} from "./input/CameraHudInteraction";
import {TransformHandleInteraction} from "./input/TransformHandleInteraction";
import {ActiveMode} from "./input/modes/ActiveMode";
import {EditMode} from "./input/modes/EditMode";
import {MoveMode} from "./input/modes/MoveMode";
import {PanMode} from "./input/modes/PanMode";
import {RotateMode} from "./input/modes/RotateMode";
import {SelectMode} from "./input/modes/SelectMode";
import type {ModeHost, ModeOptions, ToolMode} from "./input/modes/ToolMode";
import {PointerRouter} from "./input/PointerRouter";
import {RollRingInteraction} from "./input/RollRingInteraction";
import {TriadInteraction} from "./input/TriadInteraction";
import {Annotations} from "./scene/Annotations";
import {ForceArrows, type ForceOptions} from "./scene/ForceArrows";
import {HydrogenBondGuide} from "./scene/HydrogenBondGuide";
import {MoleculeNumbers} from "./scene/MoleculeNumbers";
import {FieldSurfaceMesh, type SurfacePart} from "./scene/FieldSurfaceMesh";
import {SlicePlane} from "./scene/SlicePlane";
import type {SliceDrawing} from "../layout/slice";
import {type OrbitalDrawn, type OrbitalOptions, OrbitalSurface} from "./scene/OrbitalSurface";
import type {DrawnOrbital} from "../layout/orbitals";
import type {NumberedMolecule} from "../models/MoleculeNumbersModel";
import type {HydrogenBondMark} from "../models/HydrogenBondModel";
import {PanGuide} from "./scene/PanGuide";
import {RingGuide} from "./scene/RingGuide";
import {MoleculeScene, structureKeyOf} from "./scene/MoleculeScene";
import type {Emphasis} from "../models/items";
import type {SystemView} from "../geometry/conjugation";
import {ReferenceLayer} from "./scene/ReferenceLayer";
import type {StudioViewListener} from "./StudioViewListener";
import type {ForcesResult, GeometryResult, SessionState} from "../session/messages";
import type {AngleView, Pivot, Space, Tool, TorsionView} from "../models/ToolModel";
import type {CameraEdit, CameraState} from "../models/CameraModel";
import {type Binding, dispatchKey} from "../keys/binding";
import {KEYS} from "../keys/keymap";

export type { ScreenPoint, StudioViewListener } from "./StudioViewListener";
export type { MeasurementTarget } from "./handles/BondHandleController";

/** Draws a Studio session on a canvas. */
export class StudioView {
  private readonly stage: Stage;
  private readonly kit = new Primitives();
  private readonly triad = new Triad(this.kit.labels, HUD_SIZE, HUD_MARGIN);
  private readonly ring = new RollRing(HUD_CENTRE);
  private readonly cameraHud = new CameraHud();
  private readonly lock: CameraLock;
  private readonly scene: MoleculeScene;
  private readonly annotations: Annotations;
  private readonly forceArrows: ForceArrows;
  private readonly bondGuide: HydrogenBondGuide;
  private readonly numbers: MoleculeNumbers;
  private readonly orbital: OrbitalSurface;
  private readonly fieldSurface: FieldSurfaceMesh;
  private readonly slicePlane: SlicePlane;
  private readonly rig: CameraRig;
  private readonly reference: ReferenceLayer;
  private readonly panGuide: PanGuide;
  private readonly ringGuide: RingGuide;
  private readonly fly: CameraFly;
  private readonly molecule: MoleculeHandleController;
  private readonly bonds: BondHandleController;
  private readonly modes: { select: SelectMode; move: MoveMode; rotate: RotateMode; edit: EditMode; pan: PanMode };
  private readonly active: ActiveMode;
  private readonly listeners = new Set<StudioViewListener>();

  private shown: SessionState | null = null;
  private framedSession: string | null = null;
  private readonly router: PointerRouter;
  private space: Space = "world";

  constructor(canvas: HTMLCanvasElement) {
    this.stage = new Stage({
      canvas,
      sizedBy: canvas,
      onMove: () => {
        this.reference.placeGuide();
        this.panGuide.update();
        const camera = this.rig.cameraState();
        const byUser = this.rig.byUser;
        this.listeners.forEach((listener) => listener.camera?.(camera, byUser));
      },
    });
    this.panGuide = new PanGuide(this.stage);
    this.ringGuide = new RingGuide(this.stage);
    this.scene = new MoleculeScene(this.stage, this.kit);
    this.lock = new CameraLock(this.stage);
    this.annotations = new Annotations(this.stage, this.kit, this.scene);
    this.forceArrows = new ForceArrows(this.stage, this.kit, this.scene);
    this.bondGuide = new HydrogenBondGuide(this.stage, this.kit, this.scene);
    this.numbers = new MoleculeNumbers(this.stage, this.kit, this.scene);
    this.orbital = new OrbitalSurface(this.stage, this.scene);
    this.fieldSurface = new FieldSurfaceMesh(this.stage, this.scene);
    this.slicePlane = new SlicePlane(this.stage, this.scene);
    this.rig = new CameraRig(this.stage, this.scene, () => {
      this.reference.placeReferences();
      this.molecule.sync();
    });
    this.fly = new CameraFly(this.stage, this.rig);
    this.reference = new ReferenceLayer(this.stage, this.scene, {
      space: () => this.space,
      constraint: () => this.mover.constraint,
      anchor: () => this.rig.anchor,
      guideTarget: () => this.mover.guideTarget(),
      guideWanted: () => this.mover.guideWanted(),
    });
    // zooming to the cursor moves the orbit point but not the handle anchor
    this.stage.controls.zoomToCursor = true;
    // hidden until the viewport says otherwise, avoiding a flash
    this.reference.axes.visible = false;
    this.triad.visible = true;
    this.stage.scene.add(this.scene.content, this.reference.axes, this.reference.guideFrame);

    const emit = (tell: (listener: StudioViewListener) => void): void => this.listeners.forEach(tell);
    this.bonds = new BondHandleController(this.stage, this.scene, this.lock, emit);
    this.molecule = new MoleculeHandleController({
      stage: this.stage,
      scene: this.scene,
      rig: this.rig,
      lock: this.lock,
      reference: this.reference,
      space: () => this.space,
      carry: (ids) => this.modes.move.withCarried(ids),
      blocked: () => this.modes.move.selectionLocked(),
      snapOn: () => this.modes.move.snapOn,
      moveAtoms: (moves) => this.moveAtoms(moves),
      emit,
    });

    const host: ModeHost = {
      stage: this.stage,
      scene: this.scene,
      rig: this.rig,
      lock: this.lock,
      reference: this.reference,
      annotations: this.annotations,
      cameraHud: this.cameraHud,
      panGuide: this.panGuide,
      molecule: this.molecule,
      bonds: this.bonds,
      space: () => this.space,
      moveAtoms: (moves) => this.moveAtoms(moves),
      setPlain: (plain) => this.setPlain(plain),
      setMeasured: (measured) => this.setMeasured(measured),
      emit,
      place: async (placement) => {
        for (const listener of this.listeners) {
          const made = await listener.place?.(placement);
          if (made !== undefined) {
            return made;
          }
        }
        return null;
      },
      join: async (first, second) => {
        for (const listener of this.listeners) {
          await listener.bond?.(first, second);
        }
      },
      ringGuide: this.ringGuide,
    };
    this.modes = { select: new SelectMode(host), move: new MoveMode(host), rotate: new RotateMode(host), edit: new EditMode(host), pan: new PanMode(host) };
    this.active = new ActiveMode(this.modes.select);

    this.stage.addOverlay((renderer, camera, capturing) => {
      // the triad shows in captures only with the axes
      if (!capturing || this.reference.axes.visible) {
        this.triad.draw(renderer, camera);
      }
      // the ring and camera HUD are not captured
      if (!capturing) {
        this.ring.draw(renderer);
        this.cameraHud.draw(renderer, camera);
      }
    });

    const resting = () => this.mode.resting();
    // in order of precedence; the first to take a press keeps it
    this.router = new PointerRouter(canvas, [
      new CameraHudInteraction(this.stage, this.cameraHud, this.rig, this.fly, this.lock, resting),
      new TriadInteraction(this.stage, this.triad, this.rig),
      new RollRingInteraction(this.stage, this.ring, this.lock, resting),
      new TransformHandleInteraction(this.lock, () => this.molecule.hovered || this.bonds.hovered),
      this.active,
    ]);
    window.addEventListener("keydown", this.onCaptureKey, { capture: true });
    window.addEventListener("keydown", this.onKey);

    this.rig.frameScene();
  }

  /** Sets what the pointer and keyboard do. */
  setMode(tool: Tool, options: ModeOptions): void {
    this.active.switchTo(this.modes[tool]);
    this.active.mode.configure(options);
    this.panGuide.show(this.annotations.debug && tool === "pan");
    this.fly.enabled = tool === "pan";
  }

  private get mover(): MoveMode {
    return this.mode.tool === "edit" ? this.modes.edit : this.modes.move;
  }

  private get mode(): ToolMode {
    return this.active.mode;
  }

  /** Shows a state, framing the camera on first sight of a session. */
  setState(state: SessionState): void {
    this.shown = state;
    const structureKey = structureKeyOf(state);
    this.scene.locked = new Set(state.locked);

    // the session is catching up to the pointer
    if (!this.molecule.dragging) {
      this.molecule.applyPose(state.transform);
    }
    if (structureKey === this.scene.structureKey) {
      // same reason for held atoms
      const held = new Set([...this.mode.held(), ...this.molecule.shifted]);
      this.moveAtoms(state.atoms.filter((atom) => !held.has(atom.id)).map((atom) => [atom.id, atom.position]));
      this.scene.refreshLocks();
      this.molecule.sync();
      this.reference.refreshGuide();
      this.bonds.place();
      return;
    }

    this.mode.reset();
    this.scene.structureKey = structureKey;
    this.scene.clear();
    this.annotations.forget();
    this.forceArrows.forget();
    this.bondGuide.forget();
    this.numbers.forget();
    this.orbital.forget();
    this.fieldSurface.forget();
    this.slicePlane.forget();
    this.scene.build(state);
    this.annotations.drawSystem();
    this.scene.refreshLocks();
    this.reference.refreshGuide();
    if (this.framedSession !== state.session_id) {
      this.framedSession = state.session_id;
      // use the stored camera if any, else frame the molecule
      this.rig.placeWhile(() => {
        this.rig.frameScene();
        if (state.camera) {
          this.rig.setCamera(state.camera);
        }
      });
    }
    this.molecule.sync();
    this.bonds.place();
  }

  /** Sets whether constraints and handles follow the scene's axes or the molecule's. */
  setSpace(space: Space): void {
    this.space = space;
    this.reference.placeGrid();
    this.molecule.sync();
    this.reference.refreshGuide();
  }

  /** Sets the handle anchor and rotation centre; `point` is in the scene and used only for a point pivot. */
  setPivot(pivot: Pivot, point: Vec3): void {
    this.molecule.setPivot(pivot, point);
  }

  /** Sets the bond the rotate tool turns about; null turns freely about the pivot. */
  setAxis(bond: { first: string; second: string } | null): void {
    this.molecule.setAxis(bond);
  }

  /** Moves one atom; `position` is in angstroms. */
  moveAtom(id: string, position: Vec3): void {
    this.moveAtoms([[id, position]]);
  }

  /** Moves atoms; positions are in angstroms and unknown ids are skipped. */
  moveAtoms(moves: Iterable<readonly [string, Vec3]>): void {
    if (!this.scene.moveAtoms(moves)) {
      return;
    }

    this.annotations.drawLengths();
    this.annotations.drawSystem();
    this.bonds.place();
    this.molecule.followAtoms();
    this.reference.placeGuide();
  }

  /** Tints selected, active and hovered parts. */
  setEmphasis(emphasis: Emphasis): void {
    this.scene.emphasis = emphasis;
    this.scene.refreshEmphasis();
    this.annotations.drawLengths();
    this.molecule.sync();
    this.reference.refreshGuide();
  }

  private setPlain(plain: boolean): void {
    if (plain !== this.scene.plain) {
      this.scene.plain = plain;
      this.scene.refreshEmphasis();
      this.annotations.drawLengths();
    }
  }

  private setMeasured(measured: boolean): void {
    if (measured !== this.scene.measured) {
      this.scene.measured = measured;
      this.annotations.drawLengths();
    }
  }

  /** Colours atoms by id instead of by element; null restores element colours. */
  colourAtoms(colours: ReadonlyMap<string, string> | null): void {
    this.scene.colourAtoms(colours);
  }

  /** Labels polar atoms above `threshold` (elementary charges); null labels none. */
  labelPolarity(charges: ReadonlyMap<string, number> | null, threshold: number): void {
    this.scene.labelPolarity(charges, threshold);
  }

  /** Draws per-atom force arrows; the result must match the structure shown, and null shows none. */
  showForces(result: ForcesResult | null, options: ForceOptions): void {
    this.forceArrows.show(result, options);
  }

  /** Draws a hydrogen bond; the mark must join atoms of the structure shown, and null shows none. */
  showHydrogenBond(mark: HydrogenBondMark | null): void {
    this.bondGuide.show(mark);
  }

  /** Numbers molecules of the structure shown. */
  showMoleculeNumbers(molecules: readonly NumberedMolecule[]): void {
    this.numbers.show(molecules);
  }

  /** Draws orbitals of the structure shown, gridded in its frame; returns the triangle count, or null if nothing is shown. */
  showOrbitals(orbitals: readonly DrawnOrbital[], options: OrbitalOptions): OrbitalDrawn | null {
    return this.orbital.show(orbitals, options);
  }

  /** Draws field surfaces of the structure shown, in its frame; `opacity` is 0 to 1. */
  showFieldSurface(parts: readonly SurfacePart[], opacity: number): void {
    this.fieldSurface.show(parts, opacity);
  }

  /** Draws a field slice of the structure shown; null shows none. */
  showSlice(drawing: SliceDrawing | null): void {
    this.slicePlane.show(drawing);
  }

  /** The nearer of the surface and slice under the pointer, in the structure's frame; null if neither. */
  probeField(event: { clientX: number; clientY: number }): { on: "surface" | "slice"; at: { x: number; y: number; z: number } } | null {
    const surface = this.fieldSurface.probe(event);
    const slice = this.slicePlane.probe(event);
    if (surface && (!slice || surface.distance <= slice.distance)) {
      return { on: "surface", at: surface.point };
    }
    return slice ? { on: "slice", at: slice.point } : null;
  }

  /** Marks strained geometry; null shows nothing. */
  setStrain(result: GeometryResult | null): void {
    this.annotations.setStrain(result);
  }

  /** Marks a torsion; null shows none. */
  setTorsion(torsion: TorsionView | null): void {
    this.annotations.setTorsion(torsion);
  }

  /** Marks an angle; null shows none. */
  setAngle(angle: AngleView | null): void {
    this.annotations.setAngle(angle);
  }

  setSystems(systems: readonly SystemView[]): void {
    this.annotations.setSystems(systems);
  }

  /** Captures the view, with markings and handles, as a PNG data URL. */
  capture(): string {
    return this.stage.capture();
  }

  cameraState(): CameraState {
    return this.rig.cameraState();
  }

  /** Applies a camera edit, ignoring one that would put the camera on its target. */
  setCamera(edit: CameraEdit): void {
    this.rig.setCamera(edit);
  }

  /** Centres the view on the molecule, which becomes the orbit point and handle anchor. */
  centreCamera(): void {
    this.rig.centreCamera();
  }

  /** Orbits as a drag would; `dx` and `dy` are pointer travel in pixels. */
  orbitBy(dx: number, dy: number): void {
    this.rig.orbitBy(dx, dy);
  }

  /** Pans as a drag would; `dx` and `dy` are pointer travel in pixels. */
  panBy(dx: number, dy: number): void {
    this.rig.panBy(dx, dy);
  }

  /** Resets the field of view and roll, and frames the whole molecule. */
  resetCamera(): void {
    this.rig.resetCamera();
  }

  frameScene(): void {
    this.rig.frameScene();
  }

  /** Frames the given atoms, or the whole scene if none are drawn. */
  frameAtoms(ids: readonly string[]): void {
    this.rig.frameAtoms(ids);
  }

  /** Anchors the view on an atom; an undrawn id is ignored. */
  anchorOnAtom(id: string): void {
    this.rig.anchorOnAtom(id);
  }

  /** Shows a grid, or none for null; a polar grid ignores `plane`. */
  setGrid(kind: GridKind | null, plane: GridPlaneChoice): void {
    this.reference.setGrid(kind, plane);
  }

  setAxes(visible: boolean): void {
    this.reference.setAxes(visible);
  }

  setStyle(style: Style): void {
    if (this.scene.style === style) {
      return;
    }

    this.scene.style = style;
    this.ringGuide.seeThrough(style === "spacefill");
    if (this.shown) {
      // same structure, so it is redrawn only by clearing the key
      this.scene.structureKey = "";
      this.setState(this.shown);
    }
  }

  setFinish(finish: Finish): void {
    this.kit.finish = finish;
    this.stage.setEnvironment(finish === "glossy");

    const roughness = roughnessOf(finish);
    this.scene.content.traverse((object) => {
      if (object instanceof Mesh && object.material instanceof MeshStandardMaterial) {
        object.material.roughness = roughness;
      }
    });
    this.stage.requestRender();
  }

  /** Scales lighting by `factor`, where 1 is the usual level. */
  setBrightness(factor: number): void {
    this.stage.setBrightness(factor);
  }

  /** Makes a left-button drag turn the camera in place instead of orbiting. */
  setLookAround(enabled: boolean): void {
    this.stage.lookAround = enabled;
    // the Camera tool pans with the left button unless looking around uses it
    if (this.mode.tool === "pan") {
      this.mode.enter();
    }
  }

  /** Turns debug mode on or off. */
  setDebug(enabled: boolean): void {
    this.annotations.debug = enabled;
    this.panGuide.show(enabled && this.mode.tool === "pan");
    this.reference.refreshGuide();
    this.annotations.drawLengths();
  }

  /** Registers a listener and returns its unregister function. */
  listen(listener: StudioViewListener): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  /** Releases the canvas, renderer and everything drawn. */
  dispose(): void {
    this.router.dispose();
    window.removeEventListener("keydown", this.onCaptureKey, { capture: true });
    window.removeEventListener("keydown", this.onKey);
    this.scene.clear();
    this.molecule.dispose();
    this.bonds.dispose();
    this.triad.dispose();
    this.ring.dispose();
    this.cameraHud.dispose();
    this.panGuide.dispose();
    this.ringGuide.dispose();
    this.fly.dispose();
    this.reference.dispose();
    this.kit.dispose();
    this.stage.dispose();
    this.listeners.clear();
  }

  /** Shortcuts heard in the capture phase; see {@link KEYS}. */
  private readonly captured: Binding[] = [
    {
      ...KEYS.cancelDrag,
      run: (event) => {
        if (this.molecule.dragging) {
          event.stopPropagation();
          this.molecule.cancel();
        } else if (this.bonds.dragging) {
          event.stopPropagation();
          this.bonds.cancel();
        } else if (this.mode.dragging) {
          event.stopPropagation();
          this.mode.cancelDrag();
        } else if (this.mode.dismiss?.()) {
          event.stopPropagation();
        }
      },
    },
  ];

  private readonly onCaptureKey = (event: KeyboardEvent): void => dispatchKey(this.captured, event, true);

  /** The mode's shortcuts, heard after the page. */
  private readonly onKey = (event: KeyboardEvent): void => dispatchKey(this.mode.keys(), event, false);
}
