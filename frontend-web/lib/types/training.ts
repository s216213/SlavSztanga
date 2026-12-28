/** Typy: harmonogram, dziennik, rekordy, powiadomienia, postępy. */

export type SessionMetaFields = {
  location_type?: string;
  location_label?: string;
  location_name?: string;
  session_type?: string;
  session_type_label?: string;
  starts_at_time?: string | null;
  source?: string;
  confirmation_status?: string;
};

export type TemplateDay = {
  weekday: number;
  plan_id: string;
  plan_name: string;
} & SessionMetaFields;

export type WeekTemplate = { id: string; name: string; days: TemplateDay[] };

export type ScheduleItem = {
  item_id: string;
  exercise_id: string;
  exercise_name: string;
  category: string;
  sets: number;
  reps: number;
  load_type: string;
  load_value: number;
  resolved_kg: number | null;
  set_loads?: number[];
  set_load_types?: string[];
  set_reps?: number[];
  set_resolved_kg?: (number | null)[];
  notes: string;
  source_name?: string | null;
  section?: string;
  previous?: {
    date: string;
    weight_kg: number;
    reps: number;
    rir: number | null;
  } | null;
};

export type ScheduleSession = {
  assignment_id: string;
  date: string;
  plan_id: string;
  plan_name: string;
  plan_notes: string;
  items: ScheduleItem[];
} & SessionMetaFields;

export type SessionRow = {
  assignment_id: string;
  athlete_id: string;
  slug?: string | null;
  display_name: string;
  date: string;
  plan_id: string;
  plan_name: string;
  has_log?: boolean;
} & SessionMetaFields;

export type LocationStats = {
  location_type: string;
  location_label: string;
  planned_sessions: number;
  completed_sessions: number;
  completion_percent: number;
  log_entries: number;
  volume_kg: number;
  total_reps: number;
  attendance_marked: number;
  attendance_present: number;
  attendance_percent: number;
};

export type Schedule = {
  from: string;
  to: string;
  empty_message: string | null;
  sessions: ScheduleSession[];
};

export type LogSet = {
  id: string;
  exercise_id: string;
  exercise_name: string;
  set_index: number;
  reps: number;
  weight_kg: number;
  rpe: number | null;
  rir?: number | null;
  skipped: boolean;
  success?: boolean;
  notes: string;
};

export type LogComment = {
  id: string;
  author_name: string;
  body: string;
  created_at: string;
};

export type WorkoutLog = {
  id: string;
  athlete_id: string;
  date: string;
  assignment_id: string | null;
  wellbeing: number | null;
  notes: string;
  title?: string;
  location_type?: string;
  location_label?: string;
  location_name?: string;
  session_type?: string;
  session_type_label?: string;
  starts_at_time?: string | null;
  sets: LogSet[];
  comments?: LogComment[];
};

export type PrCandidate = {
  lift: string;
  weight_kg: number;
  previous_kg: number | null;
  log_set_id: string;
};

export type Earned = { id: string; name: string; description: string };

export type LogWrite = {
  log: WorkoutLog;
  pr_candidates: PrCandidate[];
  achievements: Earned[];
};

export type RecordsView = {
  athlete_id: string;
  current: {
    snatch: number | null;
    clean_and_jerk: number | null;
    total: number | null;
    back_squat: number | null;
    front_squat: number | null;
    deadlift: number | null;
    body_weight_kg: number | null;
    sinclair: number | null;
    sex?: string | null;
  };
  history: { id: string; lift: string; weight_kg: number; achieved_on: string }[];
};

export type DashAthlete = {
  athlete_id: string;
  slug?: string | null;
  display_name: string;
  has_plan: boolean;
  exercise_count?: number;
  logged: boolean;
  present: boolean | null;
  wellbeing: number | null;
  status?: "not_started" | "in_progress" | "finished" | "absent" | "no_plan";
  sets_planned?: number;
  sets_done?: number;
  volume_kg?: number;
  week_load?: { date: string; volume_kg: number }[];
};

export type RankRow = {
  rank: number;
  athlete_id: string;
  hidden?: boolean;
  slug?: string | null;
  display_name: string;
  group_name: string | null;
  group_ids?: string[];
  group_names?: string[];
  body_weight_kg: number | null;
  snatch: number | null;
  clean_and_jerk: number | null;
  total: number | null;
  sinclair: number | null;
};

export type AchievementView = {
  id: string;
  name: string;
  description: string;
  category: string;
  earned: boolean;
  earned_at: string | null;
  progress?: number;
  target?: number;
};

export type NoteAudience = "athlete" | "coach";

/** Liczniki nieprzeczytanych powiadomień per rola (odpowiedź GET /notifications). */
export type NoteUnread = {
  athlete: number;
  coach: number;
  total: number;
};

export type Note = {
  id: string;
  kind: string;
  /** Rola, do której skierowane jest powiadomienie (brak w starszych odpowiedziach API). */
  audience?: NoteAudience;
  title: string;
  body: string;
  entity_type?: string | null;
  entity_id?: string | null;
  /** Slug zawodnika z entity_id (link /athletes/<slug>), gdy backend go zwraca. */
  entity_slug?: string | null;
  deep_link?: string | null;
  read_at: string | null;
  created_at: string;
};

export type Progress = {
  body_weight: { date: string; kg: number }[];
  records: { lift: string; date: string; kg: number }[];
  sessions: { date: string; wellbeing: number | null; volume_kg: number }[];
};

