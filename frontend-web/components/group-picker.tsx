"use client";

/**
 * Multi-wybór grup zawodnika (1.9.1): chipsy do zaznaczania wielu
 * grup naraz, np. cały klub + kategoria wagowa + grupa wiekowa.
 * Pierwsza zaznaczona jest grupą główną (widoczną w starszych apkach).
 */

import { Badge } from "@/components/ui";
import { toggleGroupId } from "@/lib/groups";
import type { Group } from "@/lib/types";

export function GroupPicker({
  groups,
  selected,
  onChange,
}: {
  groups: Group[];
  selected: string[];
  onChange: (next: string[]) => void;
}) {
  if (groups.length === 0) {
    return <p className="text-sm text-mute">Brak grup — utwórz je w zakładce Grupy.</p>;
  }
  return (
    <div>
      <div className="flex flex-wrap gap-2" role="group" aria-label="Grupy zawodnika">
        {groups.map((group) => {
          const active = selected.includes(group.id);
          const primary = selected[0] === group.id;
          return (
            <button
              key={group.id}
              type="button"
              aria-pressed={active}
              onClick={() => onChange(toggleGroupId(selected, group.id))}
              className={`inline-flex min-h-11 max-w-full items-center gap-1.5 rounded-full border px-4 text-sm font-bold break-words transition-all duration-200 ${
                active
                  ? "border-accent bg-accent text-on-accent shadow-[0_10px_24px_-12px_rgba(212,245,66,0.9)]"
                  : "border-line text-mute hover:border-accent/40 hover:text-paper"
              }`}
            >
              <span className="min-w-0 truncate">{group.name}</span>
              {primary ? <span className="shrink-0 text-[11px] font-black uppercase">główna</span> : null}
            </button>
          );
        })}
      </div>
      <p className="mt-2 text-xs text-faint">
        Zawodnik może być w kilku grupach naraz. Pierwsza zaznaczona jest grupą główną.
      </p>
    </div>
  );
}

/** Chipsy grup zawodnika do nagłówków i kart. */
export function GroupChips({ names }: { names: string[] }) {
  return (
    <>
      {names.map((name) => (
        <Badge key={name}>{name}</Badge>
      ))}
    </>
  );
}
