"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { Banner, Button, Card, Empty, Field, PageTitle, Pending, fieldClass } from "@/components/ui";
import { api } from "@/lib/api";
import { categories, lifts, t } from "@/lib/i18n/pl";
import type { Exercise, Tag } from "@/lib/types";

export function DictionaryScreen() {
  const feedback = useFeedback();
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState("");
  const [tagIds, setTagIds] = useState<string[]>([]);
  const [exercises, setExercises] = useState<Exercise[] | null>(null);
  const [tags, setTags] = useState<Tag[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [form, setForm] = useState({
    name: "",
    description: "",
    category: "akcesoria",
    video_url: "",
    record_lift: "",
  });
  const [tagName, setTagName] = useState("");
  const [formTagIds, setFormTagIds] = useState<string[]>([]);
  const [manageTags, setManageTags] = useState(false);

  function reload(nextQuery = query, nextCategory = category, nextTags = tagIds) {
    const params = new URLSearchParams();
    if (nextQuery) params.set("q", nextQuery);
    if (nextCategory) params.set("category", nextCategory);
    if (nextTags.length) params.set("tags", nextTags.join(","));
    return Promise.all([api<Exercise[]>(`/exercises?${params}`), api<Tag[]>("/tags")]).then(
      ([nextExercises, nextTagList]) => {
        setExercises(nextExercises);
        setTags(nextTagList);
      },
    );
  }

  useEffect(() => {
    void Promise.all([api<Exercise[]>("/exercises"), api<Tag[]>("/tags")])
      .then(([nextExercises, nextTagList]) => {
        setExercises(nextExercises);
        setTags(nextTagList);
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  async function createExercise(event: FormEvent) {
    event.preventDefault();
    setError(null);
    try {
      await api("/exercises", {
        method: "POST",
        body: JSON.stringify({
          name: form.name,
          description: form.description,
          category: form.category,
          video_url: form.video_url || null,
          record_lift: form.record_lift || null,
          tag_ids: formTagIds,
        }),
      });
      setForm({ ...form, name: "", description: "", video_url: "" });
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function archive(id: string) {
    const ok = await feedback.confirm("Zarchiwizować to ćwiczenie?");
    if (!ok) return;
    try {
      await api(`/exercises/${id}/archive`, { method: "POST" });
      feedback.toast("Zarchiwizowano", () => void api(`/exercises/${id}/restore`, { method: "POST" }).then(() => reload()));
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function addTag(event: FormEvent) {
    event.preventDefault();
    try {
      await api("/tags", { method: "POST", body: JSON.stringify({ name: tagName }) });
      setTagName("");
      feedback.toast("Dodano tag");
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  async function archiveTag(tag: Tag) {
    const ok = await feedback.confirm(`Zarchiwizować tag „${tag.name}”?`);
    if (!ok) return;
    try {
      await api(`/tags/${tag.id}`, { method: "DELETE" });
      setTagIds((current) => current.filter((id) => id !== tag.id));
      setFormTagIds((current) => current.filter((id) => id !== tag.id));
      feedback.toast("Zarchiwizowano tag", () =>
        void api(`/tags/${tag.id}/restore`, { method: "POST" }).then(() => reload()),
      );
      await reload();
    } catch (err) {
      setError(err instanceof Error ? err.message : t.error);
    }
  }

  return (
    <div className="flex flex-col gap-5">
      <PageTitle title={t.dictionary} />
      {error ? <Banner kind="error">{error}</Banner> : null}
      <div className="grid items-end gap-3 sm:grid-cols-[1fr_1fr_auto]">
        <Field label={t.search}>
          <input className={fieldClass} value={query} onChange={(e) => setQuery(e.target.value)} />
        </Field>
        <Field label={t.category}>
          <select className={fieldClass} value={category} onChange={(e) => setCategory(e.target.value)}>
            <option value="">Wszystkie</option>
            {Object.entries(categories).map(([key, label]) => (
              <option key={key} value={key}>
                {label}
              </option>
            ))}
          </select>
        </Field>
        <Button onClick={() => void reload()}>{t.search}</Button>
      </div>
      <div>
        <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
          <p className="text-xs font-semibold tracking-wide text-mute uppercase">
            {manageTags ? "Zarządzanie tagami — ✕ archiwizuje tag" : "Filtr tagów"}
          </p>
          <button
            type="button"
            aria-pressed={manageTags}
            onClick={() => setManageTags((current) => !current)}
            className={`min-h-11 rounded-full px-4 text-sm font-semibold ${manageTags ? "bg-accent text-on-accent" : "border border-line"}`}
          >
            {manageTags ? "Gotowe" : "Zarządzaj tagami"}
          </button>
        </div>
        <div className="flex flex-wrap gap-2">
          {tags.map((tag) => {
            const on = tagIds.includes(tag.id);
            return (
              <span key={tag.id} className="inline-flex items-center gap-1">
                <button
                  type="button"
                  aria-pressed={on}
                  className={`min-h-11 rounded-full px-3 transition-colors ${on ? "bg-accent font-semibold text-on-accent" : "border border-line hover:bg-raised"}`}
                  onClick={() => setTagIds((current) => (on ? current.filter((id) => id !== tag.id) : [...current, tag.id]))}
                >
                  {tag.name}
                </button>
                {manageTags ? (
                  <button
                    type="button"
                    aria-label={`Archiwizuj tag ${tag.name}`}
                    title="Archiwizuj tag"
                    className="ml-2 grid min-h-11 min-w-11 place-items-center rounded-full border border-danger/40 text-danger hover:bg-danger/15"
                    onClick={() => void archiveTag(tag)}
                  >
                    ✕
                  </button>
                ) : null}
              </span>
            );
          })}
        </div>
      </div>
      {!exercises ? <Pending /> : null}
      {exercises && exercises.length === 0 ? (
        <Empty
          title={t.noResults}
          text="Żadne ćwiczenie nie pasuje do wyszukiwania. Zmień frazę albo wyczyść filtry."
          action="Wyczyść filtry"
          onAction={() => {
            setQuery("");
            setCategory("");
            setTagIds([]);
            void reload("", "", []);
          }}
        />
      ) : null}
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
        {exercises?.map((exercise) => (
          <Card key={exercise.id} className="p-3.5 sm:p-4">
            <div className="flex items-start justify-between gap-3">
              <div className="min-w-0">
                <p className="text-base font-semibold sm:text-lg">{exercise.name}</p>
                <p className="text-sm text-mute">
                  {categories[exercise.category] ?? exercise.category}
                  {exercise.record_lift ? ` · ${lifts[exercise.record_lift] ?? exercise.record_lift}` : ""}
                </p>
                {exercise.description ? <p className="mt-1 line-clamp-3 text-sm">{exercise.description}</p> : null}
                {exercise.video_url ? (
                  <a className="inline-flex min-h-11 items-center text-sm text-accent" href={exercise.video_url} target="_blank" rel="noreferrer">
                    {t.video}
                  </a>
                ) : null}
                {exercise.tags.length ? <p className="mt-1 text-xs text-mute">{exercise.tags.map((tag) => tag.name).join(" · ")}</p> : null}
              </div>
              <Button tone="line" onClick={() => void archive(exercise.id)}>
                {t.archive}
              </Button>
            </div>
          </Card>
        ))}
      </div>
      <Card className="max-w-xl">
        <h2 className="mb-3 text-xl font-semibold">Nowe ćwiczenie</h2>
        <form onSubmit={createExercise} className="grid gap-3">
          <Field label={t.name}>
            <input className={fieldClass} value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
          </Field>
          <Field label={t.description}>
            <textarea className={`${fieldClass} min-h-24 py-3`} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
          </Field>
          <Field label={t.category}>
            <select className={fieldClass} value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })}>
              {Object.entries(categories).map(([key, label]) => (
                <option key={key} value={key}>
                  {label}
                </option>
              ))}
            </select>
          </Field>
          <Field label={t.video}>
            <input className={fieldClass} value={form.video_url} onChange={(e) => setForm({ ...form, video_url: e.target.value })} />
          </Field>
          <Field label="Rekord">
            <select className={fieldClass} value={form.record_lift} onChange={(e) => setForm({ ...form, record_lift: e.target.value })}>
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
          <div>
            <p className="mb-2 text-xs font-semibold tracking-wide text-mute uppercase">Tagi ćwiczenia</p>
            <div className="flex flex-wrap gap-2">
              {tags.map((tag) => {
                const on = formTagIds.includes(tag.id);
                return (
                  <button
                    key={tag.id}
                    type="button"
                    aria-pressed={on}
                    className={`min-h-11 rounded-full px-3 transition-colors ${on ? "bg-accent font-semibold text-on-accent" : "border border-line hover:bg-raised"}`}
                    onClick={() =>
                      setFormTagIds((current) => (on ? current.filter((id) => id !== tag.id) : [...current, tag.id]))
                    }
                  >
                    {tag.name}
                  </button>
                );
              })}
            </div>
          </div>
          <Button type="submit">{t.add}</Button>
        </form>
      </Card>
      <form onSubmit={addTag} className="grid max-w-xl items-end gap-3 sm:grid-cols-[1fr_auto]">
        <Field label="Nowy tag">
          <input className={fieldClass} value={tagName} onChange={(e) => setTagName(e.target.value)} />
        </Field>
        <Button type="submit">{t.add}</Button>
      </form>
    </div>
  );
}
