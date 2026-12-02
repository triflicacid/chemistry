import { useSyncExternalStore } from "react";

/** A value that notifies subscribers when replaced; it must never be mutated in place. */
export class Observable<T> {
  private readonly listeners = new Set<() => void>();

  constructor(private value: T) {}

  readonly get = (): T => this.value;

  /** Listens for changes; returns the function that unsubscribes. */
  readonly subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  };

  /** Replaces the value and notifies the listeners. */
  protected set(next: T): void {
    this.value = next;
    this.listeners.forEach((listener) => listener());
  }
}

/** Reads an observable in a component, re-rendering it on change. */
export function useObservable<T>(observable: Observable<T>): T {
  return useSyncExternalStore(observable.subscribe, observable.get);
}
