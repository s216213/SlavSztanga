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
}
