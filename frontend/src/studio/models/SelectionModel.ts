import {type Item, sameItem} from "./items";
import {Observable} from "./observable";

/** What is selected. */
export interface Selection {
  /** In the order they were selected. */
  readonly items: readonly Item[];
  /** The last selected item, or null if none is. */
  readonly active: Item | null;
}

const NOTHING: Selection = { items: [], active: null };

/** What is selected, in order, and which of it is active. */
export class SelectionModel extends Observable<Selection> {
  constructor() {
    super(NOTHING);
  }

  /** Selects an item, or deselects it if already selected; an unselected item replaces the selection unless `additive`. */
  select(item: Item, additive = false): void {
    const { items, active } = this.get();

    if (items.some((each) => sameItem(each, item))) {
      const rest = items.filter((each) => !sameItem(each, item));
      this.set({ items: rest, active: sameItem(active, item) ? (rest[rest.length - 1] ?? null) : active });
    } else if (additive) {
      this.set({ items: [...items, item], active: item });
    } else {
      this.set({ items: [item], active: item });
    }
  }

  /** Selects exactly these items; the last becomes active. */
  replace(items: readonly Item[]): void {
    if (items.length === 0) {
      this.clear();
    } else {
      this.set({ items: [...items], active: items[items.length - 1] ?? null });
    }
  }

  /** Adds the items not already selected; the last one added becomes active. */
  addAll(items: readonly Item[]): void {
    const { items: held, active } = this.get();
    const added = items.filter((item, at) => !held.some((each) => sameItem(each, item)) && items.findIndex((other) => sameItem(other, item)) === at);
    if (added.length > 0) {
      this.set({ items: [...held, ...added], active: added[added.length - 1] ?? active });
    }
  }

  /** Selects nothing. */
  clear(): void {
    if (this.get().items.length > 0) {
      this.set(NOTHING);
    }
  }

  /** Removes the items for which `doomed` is true. */
  remove(doomed: (item: Item) => boolean): void {
    const { items, active } = this.get();
    const kept = items.filter((item) => !doomed(item));
    if (kept.length === items.length) {
      return;
    }
    this.set({ items: kept, active: active && !doomed(active) ? active : (kept[kept.length - 1] ?? null) });
  }

  /** Drops the items that no longer exist. */
  prune(state: { has(item: Item): boolean }): void {
    const { items, active } = this.get();
    const kept = items.filter((item) => state.has(item));
    if (kept.length === items.length) {
      return;
    }
    this.set({ items: kept, active: active && state.has(active) ? active : (kept[kept.length - 1] ?? null) });
  }
}
