/** Typy: konto, klub, słownik, plany, grupy. */

export type Mode = "admin" | "coach" | "athlete";

export type User = {
  id: string;
  login: string;
  display_name: string;
  role: string;
  /** Wszystkie role konta (multi-role); `role` to rola główna. */
  roles?: string[];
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

