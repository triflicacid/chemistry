import { type Item, sameItem } from "./items";
import { Observable } from "./observable";

/** What the pointer is over, in the viewport or in a list. */
export class HoverModel extends Observable<Item | null> {
  constructor() {
    super(null);
  }

  /** Sets what is hovered; null for nothing. */
  hover(item: Item | null): void {
    if (!sameItem(this.get(), item)) {
      this.set(item);
    }
  }

  /** Clears the hover if its item no longer exists. */
  prune(state: { has(item: Item): boolean }): void {
    const item = this.get();
    if (item && !state.has(item)) {
      this.set(null);
    }
  }
}
