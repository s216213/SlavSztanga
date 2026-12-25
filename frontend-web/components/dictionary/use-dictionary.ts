"use client";

import { FormEvent, useEffect, useState } from "react";
import { useFeedback } from "@/components/feedback";
import { ApiError, api } from "@/lib/api";
import { t } from "@/lib/i18n/pl";
import type { Exercise, Tag } from "@/lib/types";
import { emptyForm, validateExercise, validateTagName } from "./shared";
import type { View, ExerciseForm } from "./shared";

export function useDictionary() {
  const feedback = useFeedback();
  const [view, setView] = useState<View>("active");
  const [query, setQuery] = useState("");
  const [category, setCategory] = useState("");
  const [tagIds, setTagIds] = useState<string[]>([]);
  const [exercises, setExercises] = useState<Exercise[] | null>(null);
  const [archivedExercises, setArchivedExercises] = useState<Exercise[]>([]);
  const [tags, setTags] = useState<Tag[]>([]);
  const [archivedTags, setArchivedTags] = useState<Tag[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [form, setForm] = useState<ExerciseForm>(emptyForm);
  const [formTagIds, setFormTagIds] = useState<string[]>([]);
  const [formErrors, setFormErrors] = useState<Partial<Record<keyof ExerciseForm, string>>>({});
  const [editing, setEditing] = useState<Exercise | null>(null);
  const [saving, setSaving] = useState(false);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [tagName, setTagName] = useState("");
  const [tagError, setTagError] = useState<string | null>(null);
  const [manageTags, setManageTags] = useState(false);
  const [editingTag, setEditingTag] = useState<Tag | null>(null);
  const [editingTagName, setEditingTagName] = useState("");
  const [editingTagError, setEditingTagError] = useState<string | null>(null);
  const [exerciseModal, setExerciseModal] = useState(false);
  const [tagModal, setTagModal] = useState(false);

  function reload(nextQuery = query, nextCategory = category, nextTags = tagIds) {
    const params = new URLSearchParams();
    if (nextQuery) params.set("q", nextQuery);
    if (nextCategory) params.set("category", nextCategory);
    if (nextTags.length) params.set("tags", nextTags.join(","));
    const archivedParams = new URLSearchParams(params);
    archivedParams.set("archived", "true");
    return Promise.all([
      api<Exercise[]>(`/exercises?${params}`),
      api<Exercise[]>(`/exercises?${archivedParams}`),
      api<Tag[]>("/tags"),
      api<Tag[]>("/tags?archived=true"),
    ]).then(([nextExercises, nextArchived, nextTags, nextArchivedTags]) => {
      setExercises(nextExercises);
      setArchivedExercises(nextArchived);
      setTags(nextTags);
      setArchivedTags(nextArchivedTags);
    });
  }

  useEffect(() => {
    void Promise.all([
      api<Exercise[]>("/exercises"),
      api<Exercise[]>("/exercises?archived=true"),
      api<Tag[]>("/tags"),
      api<Tag[]>("/tags?archived=true"),
    ])
      .then(([nextExercises, nextArchived, nextTags, nextArchivedTags]) => {
        setExercises(nextExercises);
        setArchivedExercises(nextArchived);
        setTags(nextTags);
        setArchivedTags(nextArchivedTags);
      })
      .catch((err: unknown) => setError(err instanceof Error ? err.message : t.error));
  }, []);

  function fail(err: unknown, fallback: string = t.error) {
    const message = err instanceof Error ? err.message : fallback;
    setError(message);
    feedback.toast(message);
  }

  function resetForm() {
    setExerciseModal(false);
    setEditing(null);
    setForm(emptyForm);
    setFormTagIds([]);
    setFormErrors({});
  }

  function startEdit(exercise: Exercise) {
    setEditing(exercise);
    setForm({
      name: exercise.name,
      description: exercise.description ?? "",
      category: exercise.category,
      video_url: exercise.video_url ?? "",
      record_lift: exercise.record_lift ?? "",
    });
    setFormTagIds(exercise.tags.map((tag) => tag.id));
    setFormErrors({});
    setError(null);
    setExerciseModal(true);
  }

  function startAddExercise() {
    resetForm();
    setError(null);
    setExerciseModal(true);
  }

  async function submitExercise(event: FormEvent) {
    event.preventDefault();
    const errors = validateExercise(form);
    setFormErrors(errors);
    if (Object.keys(errors).length > 0) {
      feedback.toast("Popraw błędy w formularzu ćwiczenia.");
      return;
    }
    setError(null);
    setSaving(true);
    const payload = {
      name: form.name.trim(),
      description: form.description.trim(),
      category: form.category,
      video_url: form.video_url.trim() || null,
      record_lift: form.record_lift || null,
      tag_ids: formTagIds,
    };
    try {
      if (editing) {
        await api(`/exercises/${editing.id}`, {
          method: "PATCH",
          body: JSON.stringify(payload),
        });
        feedback.toast(`Zapisano zmiany ćwiczenia „${payload.name}”.`);
      } else {
        await api("/exercises", { method: "POST", body: JSON.stringify(payload) });
        feedback.toast(`Dodano ćwiczenie „${payload.name}”.`);
      }
      resetForm();
      await reload();
    } catch (err) {
      fail(err, "Nie udało się zapisać ćwiczenia.");
    } finally {
      setSaving(false);
    }
  }

  async function archive(exercise: Exercise) {
    const ok = await feedback.confirm(`Zarchiwizować ćwiczenie „${exercise.name}”?`);
    if (!ok) return;
    setBusyId(exercise.id);
    try {
      await api(`/exercises/${exercise.id}/archive`, { method: "POST" });
      if (editing?.id === exercise.id) resetForm();
      feedback.toast(`Zarchiwizowano „${exercise.name}”.`, () =>
        void api(`/exercises/${exercise.id}/restore`, { method: "POST" }).then(() => reload()),
      );
      await reload();
    } catch (err) {
      fail(err, "Nie udało się zarchiwizować ćwiczenia.");
    } finally {
      setBusyId(null);
    }
  }

  async function restore(exercise: Exercise) {
    setBusyId(exercise.id);
    try {
      await api(`/exercises/${exercise.id}/restore`, { method: "POST" });
      feedback.toast(`Przywrócono „${exercise.name}”.`, () =>
        void api(`/exercises/${exercise.id}/archive`, { method: "POST" }).then(() => reload()),
      );
      await reload();
    } catch (err) {
      fail(err, "Nie udało się przywrócić ćwiczenia.");
    } finally {
      setBusyId(null);
    }
  }

  async function removePermanently(exercise: Exercise) {
    const ok = await feedback.confirm(
      `Usunąć trwale ćwiczenie „${exercise.name}”? Tej operacji nie da się cofnąć. ` +
        "Jeśli ćwiczenie jest używane w planach lub dzienniku, usunięcie zostanie odrzucone — " +
        "wtedy bezpieczniejsza jest archiwizacja.",
    );
    if (!ok) return;
    setBusyId(exercise.id);
    try {
      await api(`/exercises/${exercise.id}`, { method: "DELETE" });
      if (editing?.id === exercise.id) resetForm();
      feedback.toast(`Usunięto trwale ćwiczenie „${exercise.name}”.`);
      await reload();
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        // Ćwiczenie jest w użyciu — pokaż komunikat backendu i zaproponuj archiwizację.
        setError(err.message);
        const archiveInstead = await feedback.confirm(
          `${err.message}\n\nCzy zamiast usuwania zarchiwizować ćwiczenie „${exercise.name}”? ` +
            "Zniknie ze słownika, ale historia i plany zostaną zachowane.",
        );
        if (archiveInstead) {
          try {
            await api(`/exercises/${exercise.id}/archive`, { method: "POST" });
            if (editing?.id === exercise.id) resetForm();
            setError(null);
            feedback.toast(`Zarchiwizowano „${exercise.name}”.`, () =>
              void api(`/exercises/${exercise.id}/restore`, { method: "POST" }).then(() => reload()),
            );
            await reload();
          } catch (archiveErr) {
            fail(archiveErr, "Nie udało się zarchiwizować ćwiczenia.");
          }
        }
      } else {
        fail(err, "Nie udało się usunąć ćwiczenia.");
      }
    } finally {
      setBusyId(null);
    }
  }

  async function addTag(event: FormEvent) {
    event.preventDefault();
    const validation = validateTagName(tagName);
    setTagError(validation);
    if (validation) return;
    try {
      await api("/tags", { method: "POST", body: JSON.stringify({ name: tagName.trim() }) });
      setTagName("");
      setTagError(null);
      setTagModal(false);
      feedback.toast("Dodano tag.");
      await reload();
    } catch (err) {
      fail(err, "Nie udało się dodać tagu.");
    }
  }

  function startEditTag(tag: Tag) {
    setEditingTag(tag);
    setEditingTagName(tag.name);
    setEditingTagError(null);
  }

  async function submitTagEdit(event: FormEvent) {
    event.preventDefault();
    if (!editingTag) return;
    const validation = validateTagName(editingTagName);
    setEditingTagError(validation);
    if (validation) return;
    setBusyId(editingTag.id);
    try {
      await api(`/tags/${editingTag.id}`, {
        method: "PATCH",
        body: JSON.stringify({ name: editingTagName.trim() }),
      });
      feedback.toast(`Zmieniono nazwę tagu na „${editingTagName.trim()}”.`);
      setEditingTag(null);
      await reload();
    } catch (err) {
      fail(err, "Nie udało się zmienić nazwy tagu.");
    } finally {
      setBusyId(null);
    }
  }

  async function archiveTag(tag: Tag) {
    const ok = await feedback.confirm(`Zarchiwizować tag „${tag.name}”?`);
    if (!ok) return;
    setBusyId(tag.id);
    try {
      await api(`/tags/${tag.id}`, { method: "DELETE" });
      setTagIds((current) => current.filter((id) => id !== tag.id));
      setFormTagIds((current) => current.filter((id) => id !== tag.id));
      if (editingTag?.id === tag.id) setEditingTag(null);
      feedback.toast("Zarchiwizowano tag.", () =>
        void api(`/tags/${tag.id}/restore`, { method: "POST" }).then(() => reload()),
      );
      await reload();
    } catch (err) {
      fail(err, "Nie udało się zarchiwizować tagu.");
    } finally {
      setBusyId(null);
    }
  }

  async function restoreTag(tag: Tag) {
    setBusyId(tag.id);
    try {
      await api(`/tags/${tag.id}/restore`, { method: "POST" });
      feedback.toast(`Przywrócono tag „${tag.name}”.`);
      await reload();
    } catch (err) {
      fail(err, "Nie udało się przywrócić tagu.");
    } finally {
      setBusyId(null);
    }
  }

  const visible = view === "active" ? exercises : archivedExercises;
  const viewOptions = [
    ["active", "Aktywne", exercises?.length ?? 0],
    ["archived", "Zarchiwizowane", archivedExercises.length],
  ] as const;
  return {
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
  };
}
