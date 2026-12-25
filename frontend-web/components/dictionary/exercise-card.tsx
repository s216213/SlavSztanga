"use client";

import { Badge, Card, Icon } from "@/components/ui";
import { categories, lifts, t } from "@/lib/i18n/pl";
import type { Exercise } from "@/lib/types";

export function ExerciseCard({
  exercise,
  busy,
  isEditing,
  onEdit,
  onRestore,
  onArchive,
  onRemove,
}: {
  exercise: Exercise;
  busy: boolean;
  isEditing: boolean;
  onEdit: (exercise: Exercise) => void;
  onRestore: (exercise: Exercise) => Promise<void>;
  onArchive: (exercise: Exercise) => Promise<void>;
  onRemove: (exercise: Exercise) => Promise<void>;
}) {
  return (
    <Card
      className={`flex flex-col rounded-[24px] p-4 sm:p-5 ${
        exercise.archived ? "border-dashed opacity-80" : ""
      } ${isEditing ? "border-accent/60 shadow-[0_20px_44px_-24px_rgba(212,245,66,0.55)]" : ""}`}
    >
      <div className="flex flex-wrap items-center gap-1.5">
        <Badge tone="info">{categories[exercise.category] ?? exercise.category}</Badge>
        {exercise.record_lift ? (
          <Badge tone="warn">
            Rekord: {lifts[exercise.record_lift] ?? exercise.record_lift}
          </Badge>
        ) : null}
        {exercise.archived ? <Badge>Zarchiwizowane</Badge> : null}
        {isEditing ? <Badge tone="good">Edytowane</Badge> : null}
      </div>
      <h2 className="mt-2.5 text-lg leading-snug font-extrabold tracking-[-0.01em]">
        {exercise.name}
      </h2>
      {exercise.description ? (
        <p className="mt-1 line-clamp-3 text-sm leading-relaxed text-mute">
          {exercise.description}
        </p>
      ) : null}
      {exercise.tags.length ? (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {exercise.tags.map((tag) => (
            <span
              key={tag.id}
              className="rounded-full border border-line bg-raised/70 px-2.5 py-1 text-[11px] font-semibold text-mute"
            >
              {tag.name}
            </span>
          ))}
        </div>
      ) : null}
      {exercise.video_url ? (
        <a
          className="mt-2 inline-flex min-h-11 items-center gap-1.5 text-sm font-bold text-accent-text hover:underline"
          href={exercise.video_url}
          target="_blank"
          rel="noreferrer"
        >
          {t.video}
          <Icon name="arrowRight" />
        </a>
      ) : null}
      <div aria-hidden className="min-h-4 flex-1" />
      <div className="flex flex-wrap gap-2 border-t border-line/60 pt-3.5">
        <button
          type="button"
          disabled={busy}
          onClick={() => onEdit(exercise)}
          className="inline-flex min-h-11 items-center gap-1.5 rounded-xl border border-line bg-raised/50 px-3.5 text-[13px] font-bold transition hover:border-accent/50 hover:text-accent-text disabled:opacity-50"
        >
          <Icon name="edit" />
          Edytuj
        </button>
        {exercise.archived ? (
          <button
            type="button"
            disabled={busy}
            onClick={() => void onRestore(exercise)}
            className="inline-flex min-h-11 items-center gap-1.5 rounded-xl bg-accent px-3.5 text-[13px] font-bold text-on-accent shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)] transition hover:bg-[var(--accent-hover)] disabled:opacity-50"
          >
            <Icon name="refresh" />
            Przywróć
          </button>
        ) : (
          <button
            type="button"
            disabled={busy}
            onClick={() => void onArchive(exercise)}
            className="inline-flex min-h-11 items-center gap-1.5 rounded-xl border border-line px-3.5 text-[13px] font-bold text-mute transition hover:border-warn/50 hover:text-warn disabled:opacity-50"
          >
            <Icon name="archive" />
            {t.archive}
          </button>
        )}
        <button
          type="button"
          disabled={busy}
          onClick={() => void onRemove(exercise)}
          aria-label={`Usuń trwale ćwiczenie ${exercise.name}`}
          className="ml-auto inline-flex min-h-11 items-center gap-1.5 rounded-xl px-3 text-[13px] font-bold text-mute transition hover:bg-danger/10 hover:text-danger disabled:opacity-50"
        >
          <Icon name="trash" />
          Usuń
        </button>
      </div>
    </Card>
  );
}
