import { Mesh, Sprite, type Object3D } from "three";

/** Disposes the materials under an object, not its geometry or textures. */
export function disposeMaterials(root: Object3D): void {
  root.traverse((object) => {
    if (object instanceof Mesh || object instanceof Sprite) {
      const material = object.material;
      (Array.isArray(material) ? material : [material]).forEach((each) => each.dispose());
    }
  });
}
