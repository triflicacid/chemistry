import {
    Group,
    type LineBasicMaterial,
    type LineSegments,
    Mesh,
    MeshBasicMaterial,
    Quaternion,
    SphereGeometry,
    Vector3
} from "three";
import {makeAxes} from "../../../render/axes";
import {disposeMaterials} from "../../../render/dispose";
import type {Stage} from "../../../render/stage";
import type {Space} from "../../models/ToolModel";
import {type Constraint} from "../handles/dragPlane";
import {type Guide, makeGuide} from "../handles/moveGuides";
import {buildGrid, type GridKind, type GridPlaneChoice, snapToGrid} from "../grid";
import type {MoleculeScene} from "./MoleculeScene";

/** What the reference layer needs from its owner. */
export interface ReferenceHost {
  /** Whether constraints and handles follow the scene's axes or the molecule's. */
  space(): Space;
  /** What a dragged atom is held to. */
  constraint(): Constraint;
  /** The view's last anchor point, in the molecule's frame. */
  anchor(): Vector3;
  /** Where the move guide is drawn, in the scene, or null for nowhere. */
  guideTarget(): Vector3 | null;
  /** Whether a guide is wanted: debugging is on, atoms can be moved and there is something to move. */
  guideWanted(): boolean;
}

/** The scene axes, snap grid and move guide, positioned on the orbit anchor. */
export class ReferenceLayer {
  readonly axes = makeAxes();
  /** Rotates a guide into the frame it is drawn in: the scene's, the molecule's or the camera's. */
  readonly guideFrame = new Group();

  /** The grid being shown, or null while there is none. */
  private grid: LineSegments | null = null;
  private gridKind: GridKind = "cartesian";
  private gridPlane: GridPlaneChoice = "xz";
  private guide: Guide | null = null;
  /** The grid point a dragged atom would snap to, or null before it is first wanted. */
  private marker: Mesh | null = null;

  constructor(
    private readonly stage: Stage,
    private readonly scene: MoleculeScene,
    private readonly host: ReferenceHost,
  ) {}

  /** Moves the axes and grid onto the anchor. */
  placeReferences(): void {
    this.placeAxes();
    this.placeGrid();
  }

  /**
   * Shows a grid in one scene plane or all three, or removes it when kind is null.
   *
   * The grid is centred on the orbit anchor. In World space its lines follow the scene's axes; in Local space they turn with the molecule.
   *
   * @param plane the plane of a square grid; a polar grid ignores it
   */
  setGrid(kind: GridKind | null, plane: GridPlaneChoice): void {
    if (this.grid) {
      this.stage.scene.remove(this.grid);
      this.grid.geometry.dispose();
      (this.grid.material as LineBasicMaterial).dispose();
      this.grid = null;
    }

    if (kind) {
      this.gridKind = kind;
      this.gridPlane = plane;
      this.grid = buildGrid(kind, plane);
      this.stage.scene.add(this.grid);
      this.placeGrid();
    } else {
      this.showSnap(null);
    }
    this.stage.requestRender();
  }

  /** Whether a grid is shown, so there is something to snap to. */
  get gridShown(): boolean {
    return this.grid !== null;
  }

  /**
   * Finds the grid point nearest a point in the molecule's frame, or null while no grid is shown.
   *
   * @param held "free", an axis such as "x", or a plane such as "xz"
   */
  snap(point: Vector3, held: string): Vector3 | null {
    const { content } = this.scene;
    content.updateMatrixWorld(true);
    const snapped = this.snapWorld(content.localToWorld(point.clone()), held);
    return snapped && content.worldToLocal(snapped);
  }

  /**
   * Finds the grid point nearest a scene-space point, or null while no grid is shown.
   *
   * @param held "free", an axis such as "x", or a plane such as "xz"
   */
  snapWorld(point: Vector3, held: string): Vector3 | null {
    const grid = this.grid;
    if (!grid) {
      return null;
    }

    grid.updateMatrixWorld(true);
    const inGrid = grid.worldToLocal(point.clone());
    const [x, y, z] = snapToGrid(this.gridKind, this.gridPlane, [inGrid.x, inGrid.y, inGrid.z], held);
    return grid.localToWorld(new Vector3(x, y, z));
  }

  /** Marks a scene-space snap point, or hides the marker when null. */
  showSnap(point: Vector3 | null): void {
    if (!point) {
      if (this.marker?.visible) {
        this.marker.visible = false;
        this.stage.requestRender();
      }
      return;
    }

    if (!this.marker) {
      this.marker = new Mesh(new SphereGeometry(0.1, 16, 12), new MeshBasicMaterial({ color: 0xffb000, transparent: true, opacity: 0.85, depthTest: false }));
      this.marker.renderOrder = 10;
      this.stage.scene.add(this.marker);
    }
    this.marker.position.copy(point);
    this.marker.visible = true;
    this.stage.requestRender();
  }

  /** Moves the grid onto the anchor, turning it with the molecule in local space. */
  placeGrid(): void {
    const grid = this.grid;
    if (!grid) {
      return;
    }

    const { content } = this.scene;
    content.updateMatrixWorld(true);
    const centre = content.localToWorld(this.host.anchor().clone());
    grid.position.copy(centre);
    grid.quaternion.copy(this.host.space() === "local" ? content.quaternion : new Quaternion());
    this.stage.requestRender();
  }

  /** Moves the axes onto the anchor. */
  private placeAxes(): void {
    const { content } = this.scene;
    content.updateMatrixWorld(true);
    this.axes.position.copy(content.localToWorld(this.host.anchor().clone()));
    this.stage.requestRender();
  }

  /** Shows or hides the scene axes. */
  setAxes(visible: boolean): void {
    this.axes.visible = visible;
    this.stage.requestRender();
  }

  /** Rebuilds the guide for the current constraint, or removes it when none is wanted. */
  refreshGuide(): void {
    if (this.guide) {
      this.guideFrame.remove(this.guide.group);
      this.guide.dispose();
      this.guide = null;
    }

    if (this.host.guideWanted()) {
      this.guide = makeGuide(this.host.constraint());
      this.guideFrame.add(this.guide.group);
      this.placeGuide();
    }
    this.stage.requestRender();
  }

  /** Moves the guide to its target, facing the camera when it is a camera-facing one. */
  placeGuide(): void {
    const target = this.host.guideTarget();
    if (!this.guide || !target) {
      return;
    }

    // drawn in the frame the constraint is measured in: camera for free movement, else the molecule's or scene's axes
    this.guideFrame.position.copy(target);
    if (this.guide.facesCamera) {
      this.guideFrame.quaternion.copy(this.stage.camera.quaternion);
    } else if (this.host.space() === "local") {
      this.guideFrame.quaternion.copy(this.scene.content.quaternion);
    } else {
      this.guideFrame.quaternion.identity();
    }
    this.stage.requestRender();
  }

  /** Releases the guide, the axes and the grid. */
  dispose(): void {
    this.guide?.dispose();
    if (this.marker) {
      this.stage.scene.remove(this.marker);
      this.marker.geometry.dispose();
      (this.marker.material as MeshBasicMaterial).dispose();
      this.marker = null;
    }
    disposeMaterials(this.axes);
    this.setGrid(null, "xz");
  }
}
