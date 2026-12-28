use sqlx::sqlite::SqliteConnection;
use sqlx::{PgConnection, Sqlite, Transaction};

pub struct Executed(pub u64);

impl Executed {
    pub fn rows_affected(&self) -> u64 {
        self.0
    }
}

pub enum Tx<'c> {
    Pg(Transaction<'c, sqlx::Postgres>),
    Sqlite(Transaction<'c, Sqlite>),
}

impl Tx<'_> {
    pub fn as_tx(&mut self) -> &mut Self {
        self
    }

    pub fn pg_mut(&mut self) -> &mut PgConnection {
        match self {
            Self::Pg(tx) => tx,
            Self::Sqlite(_) => unreachable!("połączenie postgres na bazie plikowej"),
        }
    }

    pub fn sqlite_mut(&mut self) -> &mut SqliteConnection {
        match self {
            Self::Sqlite(tx) => tx,
            Self::Pg(_) => unreachable!("połączenie pliku na bazie postgres"),
        }
    }

    pub async fn commit(self) -> Result<(), sqlx::Error> {
        match self {
            Self::Pg(tx) => tx.commit().await,
            Self::Sqlite(tx) => tx.commit().await,
        }
    }
}

#[allow(clippy::clone_on_copy)]
pub fn cloned<T: Clone>(value: &T) -> T {
    value.clone()
}

pub fn sqlite_sql(sql: &str) -> String {
    let mut out = sql.to_string();
    for cast in [
        "::timestamptz",
        "::bool",
        "::text",
        "::uuid",
        "::jsonb",
        "::json",
        "::int",
        "::float8",
        "::float",
        "::date",
    ] {
        out = out.replace(cast, "");
    }
    out = rewrite_ilike(&out);
    out = replace_now(&out);
    replace_placeholders(&out)
}

/// SQLite `like` jest case-insensitive tylko dla ASCII (polskie znaki
/// diakrytyczne już nie), a Postgres `ilike` dla całości. Odwzorowujemy
/// ilike jako `lower(kolumna) like lower(wzorzec)`, żeby wyszukiwanie
/// zwracało te same trafienia na obu bazach.
fn rewrite_ilike(sql: &str) -> String {
    let mut out = String::new();
    let mut rest = sql;
    while let Some(pos) = rest.find(" ilike ") {
        let before = &rest[..pos];
        // Lewy operand: identyfikator (ew. z kropką) bezpośrednio przed ilike.
        let left_start = before
            .rfind(|ch: char| !(ch.is_ascii_alphanumeric() || ch == '_' || ch == '.'))
            .map(|idx| idx + 1)
            .unwrap_or(0);
        let left = &before[left_start..];
        let after = &rest[pos + " ilike ".len()..];
        // Prawy operand: placeholder $n albo literał.
        let right_end = after
            .find(|ch: char| !(ch.is_ascii_alphanumeric() || ch == '$' || ch == '_'))
            .unwrap_or(after.len());
        let right = &after[..right_end];
        if left.is_empty() || right.is_empty() {
            out.push_str(&rest[..pos + " ilike ".len()]);
            rest = after;
            continue;
        }
        out.push_str(&before[..left_start]);
        out.push_str(&format!("lower({left}) like lower({right})"));
        rest = &after[right_end..];
    }
    out.push_str(rest);
    out
}

fn replace_now(sql: &str) -> String {
    let mut out = String::new();
    let mut rest = sql;
    while let Some(pos) = rest.find("now()") {
        let boundary = rest[..pos]
            .chars()
            .next_back()
            .is_none_or(|ch| !ch.is_ascii_alphanumeric() && ch != '_');
        if boundary {
            out.push_str(&rest[..pos]);
            out.push_str("(strftime('%Y-%m-%dT%H:%M:%fZ','now'))");
        } else {
            out.push_str(&rest[..pos + 5]);
        }
        rest = &rest[pos + 5..];
    }
    out.push_str(rest);
    out
}

fn replace_placeholders(sql: &str) -> String {
    let chars: Vec<char> = sql.chars().collect();
    let mut out = String::new();
    let mut index = 0;
    while index < chars.len() {
        if chars[index] == '$' && chars.get(index + 1).is_some_and(|ch| ch.is_ascii_digit()) {
            let start = index + 1;
            let mut end = start;
            while chars.get(end).is_some_and(|ch| ch.is_ascii_digit()) {
                end += 1;
            }
            out.push('?');
            for ch in &chars[start..end] {
                out.push(*ch);
            }
            index = end;
        } else {
            out.push(chars[index]);
            index += 1;
        }
    }
    out
}

macro_rules! dbq_pool {
    ($db:expr, $make:expr, $finish:ident, $sql:expr $(, $bind:expr)*) => {{
        match $db.clone() {
            $crate::state::Db::Pg(pool) => ($make)($sql)
                $(.bind($crate::pg::cloned(&$bind)))*
                .$finish(&pool)
                .await,
            $crate::state::Db::Sqlite(pool) => {
                let sql = $crate::pg::sqlite_sql($sql);
                ($make)(&sql)
                    $(.bind($crate::pg::cloned(&$bind)))*
                    .$finish(&pool)
                    .await
            }
        }
    }};
}

macro_rules! dbq_tx {
    ($tx:expr, $make:expr, $finish:ident, $sql:expr $(, $bind:expr)*) => {{
        if matches!($tx.as_tx(), $crate::pg::Tx::Pg(_)) {
            let conn = $tx.pg_mut();
            ($make)($sql)
                $(.bind($crate::pg::cloned(&$bind)))*
                .$finish(conn)
                .await
        } else {
            let sql = $crate::pg::sqlite_sql($sql);
            let conn = $tx.sqlite_mut();
            ($make)(&sql)
                $(.bind($crate::pg::cloned(&$bind)))*
                .$finish(conn)
                .await
        }
    }};
}

macro_rules! dbq {
    (execute, pool $db:expr, $sql:expr $(, $bind:expr)* $(,)?) => {{
        match $db.clone() {
            $crate::state::Db::Pg(pool) => sqlx::query($sql)
                $(.bind($crate::pg::cloned(&$bind)))*
                .execute(&pool)
                .await
                .map(|result| $crate::pg::Executed(result.rows_affected())),
            $crate::state::Db::Sqlite(pool) => {
                let sql = $crate::pg::sqlite_sql($sql);
                sqlx::query(&sql)
                    $(.bind($crate::pg::cloned(&$bind)))*
                    .execute(&pool)
                    .await
                    .map(|result| $crate::pg::Executed(result.rows_affected()))
            }
        }
    }};
    (execute, tx $tx:expr, $sql:expr $(, $bind:expr)* $(,)?) => {{
        if matches!($tx.as_tx(), $crate::pg::Tx::Pg(_)) {
            let conn = $tx.pg_mut();
            sqlx::query($sql)
                $(.bind($crate::pg::cloned(&$bind)))*
                .execute(conn)
                .await
                .map(|result| $crate::pg::Executed(result.rows_affected()))
        } else {
            let sql = $crate::pg::sqlite_sql($sql);
            let conn = $tx.sqlite_mut();
            sqlx::query(&sql)
                $(.bind($crate::pg::cloned(&$bind)))*
                .execute(conn)
                .await
                .map(|result| $crate::pg::Executed(result.rows_affected()))
        }
    }};
    (fetch_one, pool $db:expr, $ty:ty, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_pool!($db, |sql| sqlx::query_as::<_, $ty>(sql), fetch_one, $sql $(, $bind)*)
    };
    (fetch_one, tx $tx:expr, $ty:ty, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_tx!($tx, |sql| sqlx::query_as::<_, $ty>(sql), fetch_one, $sql $(, $bind)*)
    };
    (fetch_optional, pool $db:expr, $ty:ty, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_pool!($db, |sql| sqlx::query_as::<_, $ty>(sql), fetch_optional, $sql $(, $bind)*)
    };
    (fetch_optional, tx $tx:expr, $ty:ty, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_tx!($tx, |sql| sqlx::query_as::<_, $ty>(sql), fetch_optional, $sql $(, $bind)*)
    };
    (fetch_all, pool $db:expr, $ty:ty, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_pool!($db, |sql| sqlx::query_as::<_, $ty>(sql), fetch_all, $sql $(, $bind)*)
    };
    (fetch_all, tx $tx:expr, $ty:ty, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_tx!($tx, |sql| sqlx::query_as::<_, $ty>(sql), fetch_all, $sql $(, $bind)*)
    };
    (scalar_one, pool $db:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_pool!($db, sqlx::query_scalar, fetch_one, $sql $(, $bind)*)
    };
    (scalar_one, tx $tx:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_tx!($tx, sqlx::query_scalar, fetch_one, $sql $(, $bind)*)
    };
    (scalar_opt, pool $db:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_pool!($db, sqlx::query_scalar, fetch_optional, $sql $(, $bind)*)
    };
    (scalar_opt, tx $tx:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_tx!($tx, sqlx::query_scalar, fetch_optional, $sql $(, $bind)*)
    };
    // Skalar nullable: zapytanie zawsze zwraca jeden wiersz, ale wartość
    // może być NULL (np. max() bez wierszy). scalar_opt by tu padł na
    // dekodowaniu NULL-a do typu nie-Option.
    (scalar_null, pool $db:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_pool!($db, sqlx::query_scalar, fetch_one, $sql $(, $bind)*)
    };
    (scalar_null, tx $tx:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_tx!($tx, sqlx::query_scalar, fetch_one, $sql $(, $bind)*)
    };
    (scalar_all, pool $db:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_pool!($db, sqlx::query_scalar, fetch_all, $sql $(, $bind)*)
    };
    (scalar_all, tx $tx:expr, $sql:expr $(, $bind:expr)* $(,)?) => {
        dbq_tx!($tx, sqlx::query_scalar, fetch_all, $sql $(, $bind)*)
    };
}

#[cfg(test)]
mod tests {
    use super::sqlite_sql;

    #[test]
    fn sqlite_sql_rewrites_postgres_bits() {
        let sql = sqlite_sql(
            "update t set a = now() where id = $1 and x = $10 and ($2::bool or name ilike $2)",
        );
        assert_eq!(
            sql,
            "update t set a = (strftime('%Y-%m-%dT%H:%M:%fZ','now')) where id = ?1 and x = ?10 and (?2 or lower(name) like lower(?2))"
        );
    }
    /// Statyczny skan wszystkich `dbq!` w src: liczba bindów musi
    /// odpowiadać najwyższemu placeholderowi $n (Postgres odrzuca
    /// zapytanie, SQLite potrafi je przepuścić — stąd test, nie runtime).
    #[test]
    fn dbq_binds_match_placeholders() {
        fn collect(dir: &std::path::Path, out: &mut Vec<std::path::PathBuf>) {
            for entry in std::fs::read_dir(dir).expect("katalog src") {
                let path = entry.expect("wpis").path();
                if path.is_dir() {
                    collect(&path, out);
                } else if path.extension().is_some_and(|ext| ext == "rs") {
                    out.push(path);
                }
            }
        }
        fn string_end(s: &[u8], i: usize) -> Option<usize> {
            if s[i] == b'"' {
                let mut j = i + 1;
                while j < s.len() {
                    match s[j] {
                        b'\\' => j += 2,
                        b'"' => return Some(j + 1),
                        _ => j += 1,
                    }
                }
                return Some(s.len());
            }
            if s[i] == b'r' {
                let mut hashes = 0;
                while s.get(i + 1 + hashes) == Some(&b'#') {
                    hashes += 1;
                }
                if s.get(i + 1 + hashes) == Some(&b'"') {
                    let close: Vec<u8> = std::iter::once(b'"')
                        .chain(std::iter::repeat_n(b'#', hashes))
                        .collect();
                    let start = i + 2 + hashes;
                    let mut j = start;
                    while j + close.len() <= s.len() {
                        if &s[j..j + close.len()] == close.as_slice() {
                            return Some(j + close.len());
                        }
                        j += 1;
                    }
                    return Some(s.len());
                }
            }
            None
        }
        fn split_top(s: &str) -> Vec<String> {
            let bytes = s.as_bytes();
            let (mut paren, mut bracket, mut brace, mut angle) = (0i32, 0i32, 0i32, 0i32);
            let mut parts = Vec::new();
            let mut start = 0;
            let mut i = 0;
            while i < bytes.len() {
                if let Some(end) = string_end(bytes, i)
                    && (bytes[i] == b'"' || bytes[i] == b'r')
                {
                    i = end;
                    continue;
                }
                match bytes[i] {
                    b'(' => paren += 1,
                    b')' => paren -= 1,
                    b'[' => bracket += 1,
                    b']' => bracket -= 1,
                    b'{' => brace += 1,
                    b'}' => brace -= 1,
                    b'<' => angle += 1,
                    b'>' => angle = (angle - 1).max(0),
                    b',' if paren == 0 && bracket == 0 && brace == 0 && angle == 0 => {
                        parts.push(s[start..i].trim().to_string());
                        start = i + 1;
                    }
                    _ => {}
                }
                i += 1;
            }
            parts.push(s[start..].trim().to_string());
            parts.into_iter().filter(|part| !part.is_empty()).collect()
        }
        fn unquote(token: &str) -> Option<String> {
            let token = token.trim().trim_start_matches('&').trim();
            let bytes = token.as_bytes();
            if token.starts_with('"') {
                return Some(token[1..token.len().saturating_sub(1)].to_string());
            }
            if token.starts_with('r') {
                let end = string_end(bytes, 0)?;
                let hashes = token
                    .strip_prefix('r')?
                    .chars()
                    .take_while(|ch| *ch == '#')
                    .count();
                return Some(token[2 + hashes..end - 1 - hashes].to_string());
            }
            None
        }

        let root = std::path::Path::new(env!("CARGO_MANIFEST_DIR")).join("src");
        let mut files = Vec::new();
        collect(&root, &mut files);
        let mut consts: std::collections::HashMap<String, String> = Default::default();
        let mut sources: Vec<(std::path::PathBuf, String)> = Vec::new();
        for file in files {
            let text = std::fs::read_to_string(&file).expect("plik rs");
            for (idx, _) in text.match_indices("const ") {
                let rest = &text[idx + 6..];
                let Some((name, after)) = rest.split_once(':') else {
                    continue;
                };
                let name = name.trim();
                if !name.chars().all(|ch| ch.is_ascii_uppercase() || ch == '_') {
                    continue;
                }
                if let Some(eq) = after.find('=') {
                    let value = after[eq + 1..].trim_start();
                    if let Some(sql) = unquote(value.split(';').next().unwrap_or_default()) {
                        consts.insert(name.to_string(), sql);
                    }
                }
            }
            sources.push((file, text));
        }
        let mut problems = Vec::new();
        let mut total = 0;
        for (file, text) in &sources {
            let bytes = text.as_bytes();
            for (idx, _) in text.match_indices(concat!("dbq", "!(")) {
                total += 1;
                let open = idx + 4;
                let (mut depth, mut i) = (0i32, open);
                while i < bytes.len() {
                    if let Some(end) = string_end(bytes, i)
                        && (bytes[i] == b'"' || bytes[i] == b'r')
                    {
                        i = end;
                        continue;
                    }
                    match bytes[i] {
                        b'(' => depth += 1,
                        b')' => {
                            depth -= 1;
                            if depth == 0 {
                                break;
                            }
                        }
                        _ => {}
                    }
                    i += 1;
                }
                let parts = split_top(&text[open + 1..i]);
                let sql_index = if parts[0].starts_with("fetch_") { 3 } else { 2 };
                let Some(token) = parts.get(sql_index) else {
                    problems.push(format!("{}: za mało argumentów dbq!", file.display()));
                    continue;
                };
                let binds = parts.len() - sql_index - 1;
                let token = token.trim().trim_start_matches('&').trim();
                // Metazmienna makra (np. $sql w export_tables): literał
                // SQL stoi w miejscu wywołania makra i nie ma bindów.
                if token.starts_with('$') {
                    continue;
                }
                let sql = if let Some(inner) = token.strip_prefix("format!(") {
                    let first = split_top(inner.trim_end_matches(')'))
                        .into_iter()
                        .next()
                        .unwrap_or_default();
                    unquote(&first).map(|mut sql| {
                        for (name, value) in &consts {
                            sql = sql.replace(&format!("{{{name}}}"), value);
                        }
                        sql
                    })
                } else if let Some(value) = consts.get(token) {
                    Some(value.clone())
                } else {
                    unquote(token)
                };
                let Some(sql) = sql else {
                    problems.push(format!(
                        "{}: nierozwiązany SQL dbq!: {}",
                        file.display(),
                        &token[..token.len().min(80)]
                    ));
                    continue;
                };
                let mut placeholders: Vec<usize> = Vec::new();
                let sql_bytes = sql.as_bytes();
                let mut j = 0;
                while j < sql_bytes.len() {
                    if sql_bytes[j] == b'\'' {
                        j += 1;
                        while j < sql_bytes.len() && sql_bytes[j] != b'\'' {
                            j += 1;
                        }
                    } else if sql_bytes[j] == b'$'
                        && sql_bytes.get(j + 1).is_some_and(u8::is_ascii_digit)
                    {
                        let mut end = j + 1;
                        while sql_bytes.get(end).is_some_and(u8::is_ascii_digit) {
                            end += 1;
                        }
                        placeholders.push(sql[j + 1..end].parse().expect("numer"));
                        j = end;
                        continue;
                    }
                    j += 1;
                }
                let max = placeholders.iter().max().copied().unwrap_or(0);
                let missing: Vec<usize> = (1..=max).filter(|n| !placeholders.contains(n)).collect();
                if max != binds || !missing.is_empty() {
                    let line = text[..idx].matches('\n').count() + 1;
                    problems.push(format!(
                        "{}:{line}: max=${max} bindów={binds} brakuje={missing:?}",
                        file.display()
                    ));
                }
            }
        }
        assert!(total > 500, "skan objął tylko {total} dbq!");
        assert!(problems.is_empty(), "{}", problems.join("\n"));
    }
}
