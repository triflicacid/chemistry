import {Observable} from "./observable";

/** A hydrogen bond to point out in the scene. */
export interface HydrogenBondMark {
  hydrogen: string;
  acceptor: string;
  /** Written beside the bond. */
  text: string;
}

/** The hydrogen bond to point out, or null for none. */
export class HydrogenBondModel extends Observable<HydrogenBondMark | null> {
  constructor() {
    super(null);
  }

  to(mark: HydrogenBondMark | null): void {
    const held = this.get();
    if (held?.hydrogen !== mark?.hydrogen || held?.acceptor !== mark?.acceptor || held?.text !== mark?.text) {
      this.set(mark);
    }
  }
}
