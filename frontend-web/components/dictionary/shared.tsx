"use client";

export type View = "active" | "archived";

export type ExerciseForm = {
  name: string;
  description: string;
  category: string;
  video_url: string;
  record_lift: string;
};

export const emptyForm: ExerciseForm = {
  name: "",
  description: "",
  category: "akcesoria",
  video_url: "",
  record_lift: "",
};

export function validateExercise(form: ExerciseForm): Partial<Record<keyof ExerciseForm, string>> {
  const errors: Partial<Record<keyof ExerciseForm, string>> = {};
  const name = form.name.trim();
  if (!name) errors.name = "Nazwa ćwiczenia jest wymagana.";
  else if (name.length < 2 || name.length > 120)
    errors.name = "Nazwa ma mieć od 2 do 120 znaków.";
  if (!form.category) errors.category = "Wybierz kategorię ćwiczenia.";
  if (form.description.trim().length > 2000)
    errors.description = "Opis może mieć do 2000 znaków.";
  const video = form.video_url.trim();
  if (video && !video.startsWith("https://"))
    errors.video_url = "Link do wideo musi zaczynać się od https://";
  else if (video.length > 500) errors.video_url = "Link do wideo może mieć do 500 znaków.";
  return errors;
}

export function validateTagName(name: string): string | null {
  const value = name.trim();
  if (!value) return "Nazwa tagu jest wymagana.";
  if (value.length < 2 || value.length > 40) return "Tag ma mieć od 2 do 40 znaków.";
  return null;
}
