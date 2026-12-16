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
};

export type Athlete = {
  user_id: string;
  coach_id: string;
  group_id: string | null;
  weight_category: string | null;
  plan_visibility: string;
  birth_date?: string | null;
  training_days?: string;
  display_name: string;
  login: string;
  sex: string | null;
  group_name: string | null;
};

export type Session = {
  access_token: string;
  refresh_token: string;
  expires_in: number;
  must_change_password: boolean;
  user: User;
};

export type Me = {
  user: User;
  athlete: Athlete | null;
  modes: Mode[];
};

export type Tag = { id: string; name: string; archived: boolean };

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
  name: string;
  athlete_count?: number;
  athlete_ids?: string[];
};

export type TemplateDay = { weekday: number; plan_id: string; plan_name: string };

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
  rest_seconds: number;
  notes: string;
  source_name?: string | null;
};

export type ScheduleSession = {
  assignment_id: string;
  date: string;
  plan_id: string;
  plan_name: string;
  plan_notes: string;
  items: ScheduleItem[];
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
  display_name: string;
  group_name: string | null;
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

export type Note = {
  id: string;
  kind: string;
  title: string;
  body: string;
  entity_type?: string | null;
  entity_id?: string | null;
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
  created_at: string;
  updated_at: string;
};

export type EventEntry = {
  event_id: string;
  athlete_id: string;
  display_name: string;
  login?: string;
  sex: string | null;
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
  updated_at: string;
};
