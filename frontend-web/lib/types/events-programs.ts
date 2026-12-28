/** Typy: zawody, plan startu, progresja, raport, programy. */

export type SportEvent = {
  id: string;
  coach_id: string;
  name: string;
  kind: string;
  starts_at: string;
  ends_at: string | null;
  location: string;
  organizer: string;
  description: string;
  url: string | null;
  registration_deadline: string | null;
  categories: string;
  departure_at?: string | null;
  departure_place?: string;
  status: string;
  visibility: string;
  group_id: string | null;
  group_name: string | null;
  coach_name: string;
  entries_count: number;
  confirmed_count: number;
  my_entry_status?: string | null;
  can_manage?: boolean;
  entries?: EventEntry[];
  /** Wybrani odbiorcy przy visibility="selected" — tylko staff, tylko w szczególe wydarzenia. */
  audience?: EventAudienceMember[];
  /** Osoby bez konta jadące na wydarzenie (staff zawsze; zgłoszony zawodnik widzi listę jadących). */
  external_participants?: ExternalParticipant[];
  created_at: string;
  updated_at: string;
};

/** Zawodnik wybrany do widoczności wydarzenia (widzi je przed zgłoszeniem). */
export type EventAudienceMember = {
  athlete_id: string;
  display_name: string;
};

/** Uczestnik wydarzenia bez konta w platformie (dopisywany przez staff). */
export type ExternalParticipant = {
  id: string;
  event_id: string;
  display_name: string;
  group_label: string | null;
  weight_category: string | null;
  note: string | null;
};

export type EventEntry = {
  event_id: string;
  athlete_id: string;
  display_name: string;
  login?: string;
  sex: string | null;
  birth_date?: string | null;
  weight_category_profile: string | null;
  group_name: string | null;
  status: string;
  weight_category: string | null;
  declared_snatch_kg: number | null;
  declared_clean_and_jerk_kg: number | null;
  body_weight_kg: number | null;
  snatch_kg: number | null;
  clean_and_jerk_kg: number | null;
  total_kg: number | null;
  sinclair: number | null;
  place: number | null;
  note: string;
  /** Prośba zawodnika o cofnięcie zgłoszenia oczekuje na decyzję trenera. */
  withdrawal_requested_at: string | null;
  updated_at: string;
};

// --- Etap 2: plan startu, progresja ---

export type StartStep = {
  lift: "snatch" | "clean_and_jerk";
  kind: "warmup" | "attempt";
  sort_order: number;
  weight_kg: number;
  reps: number;
  minutes_before: number | null;
  note: string;
};

export type AttemptSuggestion = {
  lift: string;
  record_kg: number | null;
  recent_form_kg: number | null;
  base_kg: number | null;
  attempts_kg: number[];
  warmup: { weight_kg: number; reps: number; minutes_before: number }[];
  rationale: string;
};

export type StartPlan = {
  athlete_id: string;
  display_name: string;
  entry_status: string;
  declared_snatch_kg: number | null;
  declared_clean_and_jerk_kg: number | null;
  bar_kg: number;
  collar_kg: number;
  notes: string;
  saved: boolean;
  updated_at: string | null;
  steps: StartStep[];
  suggestions: AttemptSuggestion[];
};

export type ProgressionProposal = {
  id: string;
  athlete_id: string;
  athlete_name: string;
  exercise_id: string;
  exercise_name: string;
  current_kg: number;
  proposed_kg: number;
  delta_kg: number;
  delta_percent: number;
  direction: "up" | "hold" | "deload";
  rationale: string;
  success_sets: number;
  failed_sets: number;
  success_rate: number;
  based_from: string;
  based_to: string;
  status: string;
  applied_assignments: number;
  created_at: string;
};

/** Raport miesięczny zawodnika (pozycja 8) — podgląd z backendu. */
export type MonthlyReport = {
  athlete_id: string;
  athlete_name: string;
  group_name: string | null;
  weight_category: string | null;
  month: string;
  month_label: string;
  period_from: string;
  period_to: string;
  planned_sessions: number;
  present: number;
  late: number;
  excused: number;
  absent: number;
  attendance_rate: number | null;
  logged_sessions: number;
  volume_kg: number;
  sets: number;
  reps: number;
  success_rate: number | null;
  records_in_month: {
    lift: string;
    lift_label: string;
    weight_kg: number;
    achieved_on: string;
  }[];
  snatch_kg: number | null;
  clean_and_jerk_kg: number | null;
  total_kg: number | null;
  total_delta_kg: number | null;
  body_weight_kg: number | null;
  body_weight_delta_kg: number | null;
  sinclair: number | null;
  sinclair_delta: number | null;
  sinclair_points: { date: string; total_kg: number; sinclair: number | null }[];
  weeks: { label: string; volume_kg: number; sessions: number; present: number }[];
  top_exercises: { name: string; sets: number; volume_kg: number; best_kg: number }[];
};

export type ProgramBlock = {
  id: string;
  kind: string;
  kind_label: string;
  name: string;
  start_week: number;
  end_week: number;
  goal: string;
  status: string;
  start_date: string;
  end_date: string;
};

export type ProgramWeek = {
  week_no: number;
  block_id: string | null;
  goal: string;
  percent_delta: number;
  kg_delta: number;
  sets_delta: number;
  reps_delta: number;
  deload_factor: number | null;
  is_test: boolean;
  week_start: string;
  planned_sessions: number;
  planned_volume_reps: number;
};

export type Program = {
  id: string;
  coach_id: string;
  athlete_id: string | null;
  athlete_name: string | null;
  group_id: string | null;
  name: string;
  weeks: number;
  start_date: string;
  end_date: string;
  status: string;
  visibility: string;
  template_id: string | null;
  target_event_id?: string | null;
  target_event_name?: string | null;
  target_event_date?: string | null;
  notes: string;
  blocks: ProgramBlock[];
  week_rows: ProgramWeek[];
};

export type ProgramRealization = {
  program_id: string;
  name: string;
  status: string;
  weeks: number;
  planned: number;
  done: number;
  missed: number;
  extra_sessions: number;
  completion_percent: number;
  week_rows: {
    week_no: number;
    week_start: string;
    planned: number;
    done: number;
    missed: number;
    upcoming: number;
  }[];
};

export type MyProgram = {
  program: {
    id: string;
    name: string;
    weeks: number;
    start_date: string;
    end_date: string;
    visibility: string;
    current_week: number;
    week_goal: string;
    block: {
      id: string;
      kind: string;
      kind_label: string;
      name: string;
      start_week: number;
      end_week: number;
      goal: string;
    } | null;
    next_test_date: string | null;
    days_to_test: number | null;
  } | null;
};
