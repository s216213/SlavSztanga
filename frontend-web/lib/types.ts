export type Mode = "admin" | "coach" | "athlete";

export type User = {
  id: string;
  login: string;
  display_name: string;
  role: string;
  sex: string | null;
  has_athlete_profile: boolean;
  must_change_password: boolean;
  blocked: boolean;
  /** Ukryte konto: niewidoczne na listach/rankingu dla innych, bez powiadomień od niego. */
  hidden?: boolean;
};

export type Athlete = {
  user_id: string;
  hidden?: boolean;
  /** Slug do linków /athletes/<slug> (brak w starszych odpowiedziach API). */
  slug?: string | null;
  coach_id: string;
  /** Grupa główna (starsze API); pełna lista w group_ids. */
  group_id: string | null;
  group_ids?: string[];
  group_names?: string[];
  weight_category: string | null;
  plan_visibility: string;
  birth_date?: string | null;
  training_days?: string;
  display_name: string;
  login: string;
  sex: string | null;
  group_name: string | null;
  club_id?: string | null;
  club_name?: string | null;
};

export type Session = {
  access_token: string;
  refresh_token: string;
  expires_in: number;
  must_change_password: boolean;
  user: User;
};

export type ClubRole = "club_admin" | "coach" | "athlete";

export type ClubMembership = {
  club_id: string;
  club_name: string;
  club_role: ClubRole;
};

export type Club = {
  id: string;
  name: string;
  city: string;
  address: string;
  description: string;
  my_role: ClubRole | null;
  counts?: { coaches: number; athletes: number; groups: number };
};

export type ClubCoach = {
  user_id: string;
  login: string;
  display_name: string;
  role: string;
  club_role: ClubRole;
  blocked: boolean;
  /** Ukryte konto — backend pokazuje je tylko superadminowi. */
  hidden?: boolean;
  athlete_count: number;
  group_count: number;
};

export type ClubGroup = {
  id: string;
  coach_id: string;
  coach_name: string;
  name: string;
  athlete_count: number;
  club_id: string;
};

export type ClubAthlete = {
  user_id: string;
  slug?: string | null;
  login: string;
  display_name: string;
  coach_id: string;
  coach_name: string;
  group_id: string | null;
  group_name: string | null;
  group_ids?: string[];
  group_names?: string[];
  weight_category: string | null;
  club_id: string;
  /** Ukryte konto — backend pokazuje je tylko superadminowi. */
  hidden?: boolean;
};

export type ClubDetail = {
  club: Club;
  counts: { coaches: number; athletes: number; groups: number };
  can_manage: boolean;
  coaches: ClubCoach[];
  groups: ClubGroup[];
  athletes: ClubAthlete[];
};

export type Me = {
  user: User;
  athlete: Athlete | null;
  modes: Mode[];
  clubs?: ClubMembership[];
};

export type Tag = { id: string; name: string; archived: boolean };

/** Wpis harmonogramu treningów klubu/grupy (automatyczne nieobecności). */
export type TrainingScheduleEntry = {
  id: string;
  club_id: string;
  club_name?: string;
  group_id: string | null;
  group_name?: string | null;
  /** 1 = poniedziałek … 7 = niedziela. */
  weekday: number;
  start_time: string;
  end_time: string;
  active: boolean;
};

export type Exercise = {
  id: string;
  name: string;
  description: string;
  category: string;
  video_url: string | null;
  record_lift: string | null;
  archived: boolean;
  tags: Tag[];
};

export type PlanItem = {
  id: string;
  exercise_id: string;
  exercise_name: string;
  category: string;
  record_lift: string | null;
  sets: number;
  reps: number;
  load_type: string;
  load_value: number;
  percent_basis: string | null;
  percent_exercise_id?: string | null;
  percent_exercise_name?: string | null;
  rest_seconds: number;
  notes: string;
  tempo?: string;
  complex_key?: string;
  set_loads?: number[];
  set_load_types?: string[];
  set_reps?: number[];
  section?: string;
};

export type Plan = {
  id: string;
  name: string;
  kind: string;
  notes: string;
  archived: boolean;
  items: PlanItem[];
};

export type PlanListItem = {
  id: string;
  name: string;
  kind: string;
  notes: string;
  archived: boolean;
  item_count: number;
};

export type Group = {
  id: string;
  coach_id: string;
  coach_name?: string;
  club_id?: string | null;
  name: string;
  athlete_count?: number;
  athlete_ids?: string[];
};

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
  rest_seconds: number;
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
  plates?: {
    plates_per_side: number[];
    loaded_kg: number;
    remainder_kg: number;
    exact: boolean;
  };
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
