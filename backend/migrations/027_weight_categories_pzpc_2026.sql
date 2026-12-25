-- Kategorie wagowe PZPC 2026: senior/U23/U20 kobiety 49/53/57/61/69/77/86/+86,
-- mężczyźni 60/65/70/75/85/95/110/+110; U17 dziewczęta 45/49/53/57/61/69/77/+77,
-- chłopcy 55/60/65/70/75/85/95/+95; U15 dziewczęta 41/45/49/53/57/61/69/+69,
-- chłopcy 51/55/60/65/70/75/85/+85.
-- Istniejące kategorie profilu i przyszłych zgłoszeń mapowane na najbliższą
-- nową kategorię nie mniejszą od starej (otwarta -> otwarta nowej listy),
-- wg płci i grupy wiekowej z rocznika (brak daty urodzenia = senior/U23/U20).
-- Historia startów i przeszłe zgłoszenia zostają bez zmian (kategoria z czasu zawodów).

with mapped as (
    select a.user_id,
           case
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when a.weight_category like '+%' then '+86' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 49 then '49' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 53 then '53' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 57 then '57' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 61 then '61' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 69 then '69' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 77 then '77' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 86 then '86' else '+86' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when a.weight_category like '+%' then '+77' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 45 then '45' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 49 then '49' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 53 then '53' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 57 then '57' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 61 then '61' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 69 then '69' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 77 then '77' else '+77' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when a.weight_category like '+%' then '+69' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 41 then '41' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 45 then '45' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 49 then '49' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 53 then '53' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 57 then '57' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 61 then '61' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 69 then '69' else '+69' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when a.weight_category like '+%' then '+110' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 60 then '60' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 65 then '65' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 70 then '70' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 75 then '75' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 85 then '85' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 95 then '95' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 110 then '110' else '+110' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when a.weight_category like '+%' then '+95' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 55 then '55' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 60 then '60' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 65 then '65' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 70 then '70' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 75 then '75' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 85 then '85' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 95 then '95' else '+95' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from current_date) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when a.weight_category like '+%' then '+85' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 51 then '51' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 55 then '55' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 60 then '60' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 65 then '65' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 70 then '70' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 75 then '75' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 85 then '85' else '+85' end
        else a.weight_category
    end as category
    from athletes a
    join users u on u.id = a.user_id
    where a.weight_category ~ '^\+?[0-9]+$'
      and u.sex in ('male', 'female')
)
update athletes a
set weight_category = m.category, updated_at = now()
from mapped m
where m.user_id = a.user_id
  and a.weight_category is distinct from m.category;

with mapped as (
    select ee.event_id, ee.athlete_id,
           case
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when ee.weight_category like '+%' then '+86' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 49 then '49' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 53 then '53' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 57 then '57' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 61 then '61' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 69 then '69' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 77 then '77' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 86 then '86' else '+86' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when ee.weight_category like '+%' then '+77' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 45 then '45' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 49 then '49' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 53 then '53' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 57 then '57' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 61 then '61' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 69 then '69' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 77 then '77' else '+77' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when ee.weight_category like '+%' then '+69' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 41 then '41' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 45 then '45' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 49 then '49' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 53 then '53' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 57 then '57' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 61 then '61' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 69 then '69' else '+69' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when ee.weight_category like '+%' then '+110' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 60 then '60' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 65 then '65' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 70 then '70' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 75 then '75' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 85 then '85' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 95 then '95' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 110 then '110' else '+110' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when ee.weight_category like '+%' then '+95' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 55 then '55' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 60 then '60' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 65 then '65' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 70 then '70' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 75 then '75' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 85 then '85' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 95 then '95' else '+95' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 15 then 'u15'
            when a.birth_date is not null
             and extract(year from e.starts_at) - extract(year from a.birth_date) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when ee.weight_category like '+%' then '+85' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 51 then '51' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 55 then '55' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 60 then '60' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 65 then '65' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 70 then '70' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 75 then '75' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 85 then '85' else '+85' end
        else ee.weight_category
    end as category
    from event_entries ee
    join events e on e.id = ee.event_id
    join users u on u.id = ee.athlete_id
    left join athletes a on a.user_id = ee.athlete_id
    where ee.weight_category ~ '^\+?[0-9]+$'
      and u.sex in ('male', 'female')
      and e.starts_at >= current_date
)
update event_entries ee
set weight_category = m.category, updated_at = now()
from mapped m
where m.event_id = ee.event_id
  and m.athlete_id = ee.athlete_id
  and ee.weight_category is distinct from m.category;
