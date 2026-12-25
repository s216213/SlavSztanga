//! Raport miesięczny zawodnika (pozycja 8): dane do podglądu JSON i
//! generowanie PDF na backendzie — frekwencja, rekordy, Sinclair, wykresy
//! (objętość tygodniowa, forma) i najczęstsze ćwiczenia.
//!
//! PDF składamy ręcznie (bez nowej zależności): A4, ciemny nagłówek z
//! limonką jak web, osadzony Liberation Sans z polskimi znakami
//! (`report_font`, base64). Tekst idzie jako glify Identity-H z mapą
//! ToUnicode, więc polskie znaki działają też przy kopiowaniu z PDF-a.

use base64::Engine;
use chrono::NaiveDate;
use serde::Serialize;
use std::collections::HashMap;

mod assemble;
mod model;
mod page;
mod render;

use self::assemble::*;
pub use self::model::*;
use self::page::*;
pub use self::render::*;
