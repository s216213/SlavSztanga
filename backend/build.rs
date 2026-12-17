use std::env;
use std::fs;
use std::path::PathBuf;

fn main() {
    let manifest_dir = PathBuf::from(env::var("CARGO_MANIFEST_DIR").unwrap());
    let candidates = [
        manifest_dir.join("../VERSION.toml"),
        PathBuf::from("/VERSION.toml"),
        manifest_dir.join("VERSION.toml"),
    ];
    let version_file = candidates
        .into_iter()
        .find(|path| path.exists())
        .expect("brak VERSION.toml (szukano ../VERSION.toml, /VERSION.toml, ./VERSION.toml)");
    println!("cargo:rerun-if-changed={}", version_file.display());
    let text = fs::read_to_string(&version_file).expect("nie udało się odczytać VERSION.toml");
    let version = text
        .lines()
        .find_map(|line| {
            let line = line.trim();
            line.strip_prefix("version")?
                .trim()
                .strip_prefix('=')?
                .trim()
                .trim_matches('"')
                .to_string()
                .into()
        })
        .expect("brak version w VERSION.toml");
    println!("cargo:rustc-env=SLAVSZTANGA_VERSION={version}");
    // Najniższe obsługiwane versionCode aplikacji (kompatybilność API,
    // zwracane w GET /health). Brak = 0, czyli bez wymuszania aktualizacji.
    for (key, env_name) in [
        (
            "min_athlete_android_version_code",
            "SLAVSZTANGA_MIN_ATHLETE_CODE",
        ),
        (
            "min_trainer_android_version_code",
            "SLAVSZTANGA_MIN_TRAINER_CODE",
        ),
        ("athlete_android_version_code", "SLAVSZTANGA_ATHLETE_CODE"),
        ("trainer_android_version_code", "SLAVSZTANGA_TRAINER_CODE"),
    ] {
        let code = text
            .lines()
            .find_map(|line| {
                let line = line.trim();
                line.strip_prefix(key)?
                    .trim()
                    .strip_prefix('=')?
                    .trim()
                    .parse::<u32>()
                    .ok()
            })
            .unwrap_or(0);
        println!("cargo:rustc-env={env_name}={code}");
    }
}
