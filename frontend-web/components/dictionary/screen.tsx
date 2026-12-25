"use client";

import { CollapsibleSection } from "@/components/collapsible";
import { Modal } from "@/components/modal";
import { Banner, Button, Card, Empty, Field, Icon, Pending, fieldClass } from "@/components/ui";
import { categories, lifts, t } from "@/lib/i18n/pl";
import { ExerciseCard } from "./exercise-card";
import { TagModals } from "./tag-modals";
import { useDictionary } from "./use-dictionary";

export function DictionaryScreen() {
  const {
    view,
    setView,
    query,
    setQuery,
    category,
    setCategory,
    tagIds,
    setTagIds,
    exercises,
    tags,
    archivedTags,
    error,
    setError,
    form,
    setForm,
    formTagIds,
    setFormTagIds,
    formErrors,
    editing,
    saving,
    busyId,
    tagName,
    setTagName,
    tagError,
    setTagError,
    manageTags,
    setManageTags,
    editingTag,
    setEditingTag,
    editingTagName,
    setEditingTagName,
    editingTagError,
    exerciseModal,
    tagModal,
    setTagModal,
    reload,
    resetForm,
    startEdit,
    startAddExercise,
    submitExercise,
    archive,
    restore,
    removePermanently,
    addTag,
    startEditTag,
    submitTagEdit,
    archiveTag,
    restoreTag,
    visible,
    viewOptions,
  } = useDictionary();

  return (
    <div className="flex flex-col gap-5">
      <header className="relative overflow-hidden rounded-[28px] border border-line bg-[linear-gradient(150deg,var(--raised),var(--card)_58%)] p-5 shadow-[0_24px_56px_-32px_rgba(0,0,0,0.9)] sm:p-7">
        <span aria-hidden className="pointer-events-none absolute -top-24 -right-16 h-56 w-56 rounded-full bg-accent/15 blur-3xl" />
        <span aria-hidden className="pointer-events-none absolute inset-x-0 top-0 h-px bg-[linear-gradient(90deg,transparent,rgba(212,245,66,0.55),transparent)]" />
        <div className="relative flex flex-wrap items-end justify-between gap-x-8 gap-y-5">
          <div className="min-w-0">
            <p className="flex items-center gap-2 text-[11px] font-black tracking-[0.22em] text-accent-text uppercase">
              <span aria-hidden className="h-1.5 w-1.5 rounded-full bg-accent" />
              Słownik
            </p>
            <h1 className="mt-2 text-3xl leading-none font-black tracking-[-0.03em] sm:text-4xl">
              {t.dictionary}
            </h1>
            <p className="mt-2.5 max-w-xl text-sm leading-relaxed text-mute">
              Ćwiczenia z kategoriami i tagami partii mięśniowych. Dodawaj, edytuj,
              archiwizuj i przywracaj — nazwy wyłącznie po polsku.
            </p>
          </div>
          <div
            className="grid grid-cols-2 gap-1 rounded-2xl border border-line bg-ink p-1"
            role="group"
            aria-label="Widok słownika"
          >
            {viewOptions.map(([key, label, count]) => {
              const active = view === key;
              return (
                <button
                  key={key}
                  type="button"
                  aria-pressed={active}
                  onClick={() => setView(key)}
                  className={`inline-flex min-h-11 items-center justify-center gap-2 rounded-xl px-3 text-sm font-bold whitespace-nowrap transition-all duration-200 sm:px-4 ${
                    active
                      ? "bg-accent text-on-accent shadow-[0_10px_24px_-12px_rgba(212,245,66,0.9)]"
                      : "text-mute hover:bg-raised hover:text-paper"
                  }`}
                >
                  {label}
                  <span
                    aria-hidden
                    className={`grid min-h-5 min-w-5 place-items-center rounded-full px-1 text-[11px] leading-none font-black tabular-nums ${
                      active ? "bg-on-accent/15 text-on-accent" : "bg-raised text-faint"
                    }`}
                  >
                    {count}
                  </span>
                </button>
              );
            })}
          </div>
        </div>
      </header>

      {error ? (
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-0 flex-1">
            <Banner kind="error">{error}</Banner>
          </div>
          <Button tone="line" onClick={() => setError(null)}>
            Zamknij
          </Button>
        </div>
      ) : null}

      <Card className="rounded-[24px] p-4 sm:p-5">
        <form
          className="grid items-end gap-3 sm:grid-cols-[1fr_1fr_auto]"
          onSubmit={(event) => {
            event.preventDefault();
            void reload();
          }}
        >
          <Field label={t.search}>
            <input
              className={`${fieldClass} rounded-2xl px-3.5`}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Np. rwanie, przysiad, ciąg…"
            />
          </Field>
          <Field label={t.category}>
            <select
              className={`${fieldClass} rounded-2xl px-3.5`}
              value={category}
              onChange={(e) => setCategory(e.target.value)}
            >
              <option value="">Wszystkie</option>
              {Object.entries(categories).map(([key, label]) => (
                <option key={key} value={key}>
                  {label}
                </option>
              ))}
            </select>
          </Field>
          <Button type="submit">
            <Icon name="search" />
            {t.search}
          </Button>
        </form>
        <div className="mt-4 border-t border-line/60 pt-4">
          <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
            <p className="text-xs font-bold tracking-wide text-mute uppercase">
              {manageTags
                ? "Zarządzanie tagami — edytuj nazwę albo archiwizuj"
                : "Filtr tagów partii mięśniowych"}
            </p>
            <button
              type="button"
              aria-pressed={manageTags}
              onClick={() => {
                setManageTags((current) => !current);
                setEditingTag(null);
              }}
              className={`min-h-11 rounded-full px-4 text-sm font-bold transition ${
                manageTags
                  ? "bg-accent text-on-accent"
                  : "border border-line text-mute hover:border-accent/40 hover:text-paper"
              }`}
            >
              {manageTags ? "Gotowe" : "Zarządzaj tagami"}
            </button>
          </div>
          {tags.length === 0 ? (
            <p className="text-sm text-mute">Brak aktywnych tagów — dodaj pierwszy przyciskiem „Dodaj tag”.</p>
          ) : (
            <div className="flex flex-wrap gap-2">
              {tags.map((tag) => {
                const on = tagIds.includes(tag.id);
                return (
                  <span key={tag.id} className="inline-flex items-center gap-1.5">
                    <button
                      type="button"
                      aria-pressed={on}
                      className={`min-h-11 rounded-full px-3.5 text-sm transition-all duration-200 ${
                        on
                          ? "bg-accent font-bold text-on-accent shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)]"
                          : "border border-line text-mute hover:border-accent/40 hover:text-paper"
                      }`}
                      onClick={() =>
                        setTagIds((current) =>
                          on ? current.filter((id) => id !== tag.id) : [...current, tag.id],
                        )
                      }
                    >
                      {tag.name}
                    </button>
                    {manageTags ? (
                      <>
                        <button
                          type="button"
                          aria-label={`Edytuj nazwę tagu ${tag.name}`}
                          title="Edytuj nazwę tagu"
                          disabled={busyId === tag.id}
                          className="grid min-h-11 min-w-11 place-items-center rounded-full border border-line text-mute transition hover:border-accent/50 hover:text-accent-text disabled:opacity-50"
                          onClick={() => startEditTag(tag)}
                        >
                          <Icon name="edit" />
                        </button>
                        <button
                          type="button"
                          aria-label={`Archiwizuj tag ${tag.name}`}
                          title="Archiwizuj tag"
                          disabled={busyId === tag.id}
                          className="grid min-h-11 min-w-11 place-items-center rounded-full border border-danger/40 text-danger transition hover:bg-danger/15 disabled:opacity-50"
                          onClick={() => void archiveTag(tag)}
                        >
                          <Icon name="archive" />
                        </button>
                      </>
                    ) : null}
                  </span>
                );
              })}
            </div>
          )}
          {view === "archived" && archivedTags.length > 0 ? (
            <div className="mt-4 border-t border-line/60 pt-4">
              <p className="mb-2.5 text-xs font-bold tracking-wide text-mute uppercase">
                Zarchiwizowane tagi
              </p>
              <div className="flex flex-wrap gap-2">
                {archivedTags.map((tag) => (
                  <span
                    key={tag.id}
                    className="inline-flex items-center gap-2 rounded-full border border-dashed border-line py-1 pr-1 pl-3.5 text-sm text-mute"
                  >
                    {tag.name}
                    <button
                      type="button"
                      disabled={busyId === tag.id}
                      onClick={() => void restoreTag(tag)}
                      className="inline-flex min-h-9 items-center gap-1.5 rounded-full bg-accent px-3 text-xs font-bold text-on-accent transition hover:bg-[var(--accent-hover)] disabled:opacity-50"
                    >
                      <Icon name="refresh" />
                      Przywróć
                    </button>
                  </span>
                ))}
              </div>
            </div>
          ) : null}
        </div>
      </Card>

      <div className="flex flex-wrap gap-2">
        <Button onClick={startAddExercise}>
          <Icon name="plus" />
          Dodaj ćwiczenie
        </Button>
        <Button tone="line" onClick={() => { setTagError(null); setTagModal(true); }}>
          <Icon name="plus" />
          Dodaj tag
        </Button>
        <p className="ml-auto hidden items-center text-xs text-faint lg:inline-flex">
          Nazwę tagu zmienisz w trybie „Zarządzaj tagami” nad listą.
        </p>
      </div>

      {!exercises ? <Pending /> : null}
      {exercises && visible && visible.length === 0 ? (
        <Empty
          title={view === "archived" ? "Brak zarchiwizowanych ćwiczeń" : t.noResults}
          text={
            view === "archived"
              ? "Zarchiwizowane ćwiczenia pojawią się tutaj — będziesz mógł je przywrócić albo usunąć trwale."
              : "Żadne ćwiczenie nie pasuje do wyszukiwania. Zmień frazę albo wyczyść filtry."
          }
          action="Wyczyść filtry"
          onAction={() => {
            setQuery("");
            setCategory("");
            setTagIds([]);
            void reload("", "", []);
          }}
        />
      ) : null}

      {Object.entries(categories).map(([key, label]) => {
        const rows = (visible ?? []).filter((exercise) => exercise.category === key);
        if (rows.length === 0) return null;
        return (
          <CollapsibleSection key={key} id={`dictionary-${key}`} title={label} count={rows.length}>
            <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
              {rows.map((exercise) => (
                <ExerciseCard
                  key={exercise.id}
                  exercise={exercise}
                  busy={busyId === exercise.id}
                  isEditing={editing?.id === exercise.id}
                  onEdit={startEdit}
                  onRestore={restore}
                  onArchive={archive}
                  onRemove={removePermanently}
                />
              ))}
            </div>
          </CollapsibleSection>
        );
      })}
      {(visible ?? []).filter((exercise) => !(exercise.category in categories)).length > 0 ? (
        <CollapsibleSection id="dictionary-other" title="Pozostałe" count={(visible ?? []).filter((exercise) => !(exercise.category in categories)).length}>
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {(visible ?? []).filter((exercise) => !(exercise.category in categories)).map((exercise) => (
              <ExerciseCard key={exercise.id} exercise={exercise} busy={busyId === exercise.id}
                isEditing={editing?.id === exercise.id} onEdit={startEdit} onRestore={restore}
                onArchive={archive} onRemove={removePermanently} />
            ))}
          </div>
        </CollapsibleSection>
      ) : null}

      <Modal
        open={exerciseModal}
        onClose={() => { if (!saving) resetForm(); }}
        icon={editing ? "edit" : "plus"}
        wide
        title={editing ? `Edytuj ćwiczenie: ${editing.name}` : "Nowe ćwiczenie"}
        hint={
          editing
            ? "Zmień dane i zapisz — plany i dziennik zobaczą nową wersję."
            : "Dodaj ćwiczenie do słownika wraz z tagami partii mięśniowych."
        }
      >
        <form onSubmit={submitExercise} className="grid gap-4" noValidate>
          <Field label={`${t.name} *`} error={formErrors.name}>
            <input
              className={`${fieldClass} rounded-2xl px-3.5`}
              value={form.name}
              maxLength={120}
              onChange={(e) => setForm({ ...form, name: e.target.value })}
              placeholder="Np. Rwanie z kolan"
              aria-invalid={Boolean(formErrors.name)}
            />
          </Field>
          <Field label={t.description} error={formErrors.description}>
            <textarea
              className={`${fieldClass} min-h-24 rounded-2xl px-3.5 py-3 leading-relaxed`}
              value={form.description}
              maxLength={2000}
              onChange={(e) => setForm({ ...form, description: e.target.value })}
              placeholder="Technika, wskazówki, tempo…"
            />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label={`${t.category} *`} error={formErrors.category}>
              <select
                className={`${fieldClass} rounded-2xl px-3.5`}
                value={form.category}
                onChange={(e) => setForm({ ...form, category: e.target.value })}
              >
                {Object.entries(categories).map(([key, label]) => (
                  <option key={key} value={key}>
                    {label}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Rekord (record_lift)">
              <select
                className={`${fieldClass} rounded-2xl px-3.5`}
                value={form.record_lift}
                onChange={(e) => setForm({ ...form, record_lift: e.target.value })}
              >
                <option value="">Brak</option>
                {Object.entries(lifts)
                  .filter(([key]) => key !== "total")
                  .map(([key, label]) => (
                    <option key={key} value={key}>
                      {label}
                    </option>
                  ))}
              </select>
            </Field>
          </div>
          <Field label={`${t.video} (https://…)`} error={formErrors.video_url}>
            <input
              className={`${fieldClass} rounded-2xl px-3.5`}
              value={form.video_url}
              inputMode="url"
              onChange={(e) => setForm({ ...form, video_url: e.target.value })}
              placeholder="https://…"
              aria-invalid={Boolean(formErrors.video_url)}
            />
          </Field>
          <div>
            <p className="mb-2 text-xs font-bold tracking-wide text-mute uppercase">
              Tagi partii mięśniowych
            </p>
            {tags.length === 0 ? (
              <p className="text-sm text-mute">Brak aktywnych tagów — zamknij okno i dodaj tag przyciskiem „Dodaj tag”.</p>
            ) : (
              <div className="flex flex-wrap gap-2">
                {tags.map((tag) => {
                  const on = formTagIds.includes(tag.id);
                  return (
                    <button
                      key={tag.id}
                      type="button"
                      aria-pressed={on}
                      className={`min-h-11 rounded-full px-3.5 text-sm transition-all duration-200 ${
                        on
                          ? "bg-accent font-bold text-on-accent shadow-[0_10px_24px_-14px_rgba(212,245,66,0.9)]"
                          : "border border-line text-mute hover:border-accent/40 hover:text-paper"
                      }`}
                      onClick={() =>
                        setFormTagIds((current) =>
                          on ? current.filter((id) => id !== tag.id) : [...current, tag.id],
                        )
                      }
                    >
                      {tag.name}
                    </button>
                  );
                })}
              </div>
            )}
          </div>
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={saving}>
              <Icon name={editing ? "check" : "plus"} />
              {saving
                ? "Zapisywanie…"
                : editing
                  ? "Zapisz zmiany"
                  : "Dodaj ćwiczenie"}
            </Button>
            {editing ? (
              <Button tone="line" onClick={resetForm} disabled={saving}>
                Anuluj edycję
              </Button>
            ) : null}
          </div>
        </form>
      </Modal>

      <TagModals
        tagModal={tagModal}
        setTagModal={setTagModal}
        addTag={addTag}
        tagError={tagError}
        tagName={tagName}
        setTagName={setTagName}
        editingTag={editingTag}
        setEditingTag={setEditingTag}
        submitTagEdit={submitTagEdit}
        editingTagError={editingTagError}
        editingTagName={editingTagName}
        setEditingTagName={setEditingTagName}
        busyId={busyId}
      />
    </div>
  );
}
