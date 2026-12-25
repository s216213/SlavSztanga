-- Kategorie wagowe PZPC 2026 (SQLite dev; produkcja: PostgreSQL). Patrz PG 027.

with mapped as (
    select a.user_id,
           case
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when a.weight_category like '+%' then '+86' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 49 then '49' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 53 then '53' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 57 then '57' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 61 then '61' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 69 then '69' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 77 then '77' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 86 then '86' else '+86' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when a.weight_category like '+%' then '+77' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 45 then '45' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 49 then '49' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 53 then '53' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 57 then '57' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 61 then '61' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 69 then '69' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 77 then '77' else '+77' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when a.weight_category like '+%' then '+69' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 41 then '41' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 45 then '45' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 49 then '49' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 53 then '53' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 57 then '57' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 61 then '61' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 69 then '69' else '+69' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when a.weight_category like '+%' then '+110' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 60 then '60' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 65 then '65' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 70 then '70' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 75 then '75' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 85 then '85' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 95 then '95' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 110 then '110' else '+110' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when a.weight_category like '+%' then '+95' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 55 then '55' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 60 then '60' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 65 then '65' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 70 then '70' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 75 then '75' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 85 then '85' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 95 then '95' else '+95' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(strftime('%Y', 'now') as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when a.weight_category like '+%' then '+85' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 51 then '51' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 55 then '55' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 60 then '60' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 65 then '65' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 70 then '70' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 75 then '75' when a.weight_category not like '+%' and cast(a.weight_category as integer) <= 85 then '85' else '+85' end
        else a.weight_category
    end as category
    from athletes a
    join users u on u.id = a.user_id
    where replace(a.weight_category, '+', '') not glob '*[^0-9]*' and length(replace(a.weight_category, '+', '')) > 0
      and u.sex in ('male', 'female')
)
update athletes
set weight_category = (select m.category from mapped m where m.user_id = athletes.user_id),
    updated_at = strftime('%Y-%m-%dT%H:%M:%fZ', 'now')
where user_id in (select user_id from mapped)
  and weight_category is not (select m.category from mapped m where m.user_id = athletes.user_id);

with mapped as (
    select ee.event_id, ee.athlete_id,
           case
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when ee.weight_category like '+%' then '+86' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 49 then '49' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 53 then '53' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 57 then '57' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 61 then '61' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 69 then '69' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 77 then '77' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 86 then '86' else '+86' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when ee.weight_category like '+%' then '+77' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 45 then '45' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 49 then '49' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 53 then '53' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 57 then '57' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 61 then '61' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 69 then '69' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 77 then '77' else '+77' end
        when u.sex = 'female' and (case
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when ee.weight_category like '+%' then '+69' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 41 then '41' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 45 then '45' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 49 then '49' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 53 then '53' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 57 then '57' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 61 then '61' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 69 then '69' else '+69' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'senior' then case when ee.weight_category like '+%' then '+110' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 60 then '60' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 65 then '65' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 70 then '70' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 75 then '75' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 85 then '85' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 95 then '95' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 110 then '110' else '+110' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u17' then case when ee.weight_category like '+%' then '+95' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 55 then '55' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 60 then '60' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 65 then '65' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 70 then '70' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 75 then '75' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 85 then '85' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 95 then '95' else '+95' end
        when u.sex = 'male' and (case
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 15 then 'u15'
            when a.birth_date is not null
             and cast(substr(e.starts_at, 1, 4) as integer) - cast(substr(a.birth_date, 1, 4) as integer) <= 17 then 'u17'
            else 'senior'
        end) = 'u15' then case when ee.weight_category like '+%' then '+85' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 51 then '51' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 55 then '55' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 60 then '60' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 65 then '65' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 70 then '70' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 75 then '75' when ee.weight_category not like '+%' and cast(ee.weight_category as integer) <= 85 then '85' else '+85' end
        else ee.weight_category
    end as category
    from event_entries ee
    join events e on e.id = ee.event_id
    join users u on u.id = ee.athlete_id
    left join athletes a on a.user_id = ee.athlete_id
    where replace(ee.weight_category, '+', '') not glob '*[^0-9]*' and length(replace(ee.weight_category, '+', '')) > 0
      and u.sex in ('male', 'female')
      and e.starts_at >= date('now')
)
update event_entries
set weight_category = (
        select m.category from mapped m
        where m.event_id = event_entries.event_id and m.athlete_id = event_entries.athlete_id),
    updated_at = strftime('%Y-%m-%dT%H:%M:%fZ', 'now')
where (event_id, athlete_id) in (select event_id, athlete_id from mapped)
  and weight_category is not (
        select m.category from mapped m
        where m.event_id = event_entries.event_id and m.athlete_id = event_entries.athlete_id);
