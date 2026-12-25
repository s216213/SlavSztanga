use std::collections::BTreeSet;
use std::fs;
use std::path::PathBuf;

fn names(dir: &str) -> BTreeSet<String> {
    let root = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join(dir);
    fs::read_dir(&root)
        .unwrap_or_else(|err| panic!("nie można czytać {}: {err}", root.display()))
        .filter_map(|entry| entry.ok())
        .map(|entry| entry.file_name().to_string_lossy().into_owned())
        .filter(|name| name.ends_with(".sql"))
        .collect()
}

#[test]
fn postgres_and_sqlite_migrations_have_the_same_files() {
    let pg = names("migrations");
    let sqlite = names("migrations_sqlite");
    assert_eq!(pg, sqlite, "dryf migracji: PG={pg:?} SQLite={sqlite:?}");
    assert!(pg.iter().any(|name| name.starts_with("031_")));
    assert!(pg.iter().any(|name| name.starts_with("032_")));
}
