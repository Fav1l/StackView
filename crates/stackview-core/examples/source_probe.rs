//! Source corpus probe: parse real demo files, report the normalised inventory.
//! Usage: cargo run -p stackview-core --example source_probe -- <file> [<file>...]

use std::collections::BTreeMap;
use std::env;
use std::fs;

use stackview_core::sources::{ContentKind, Readiness, parse_source_payload};

fn main() {
    let paths: Vec<String> = env::args().skip(1).collect();
    if paths.is_empty() {
        eprintln!("usage: source_probe <source-file> [...]");
        std::process::exit(2);
    }
    for path in paths {
        let bytes = fs::read(&path).expect("read source payload");
        match parse_source_payload(&bytes) {
            Ok(batch) => {
                let mut formats = BTreeMap::new();
                let mut kinds = BTreeMap::new();
                let mut readiness = BTreeMap::new();
                let mut missing = BTreeMap::new();
                let mut script_sources = 0usize;
                let mut login_sources = 0usize;
                let mut enabled = 0usize;
                let mut novel_text = 0usize;
                let mut candidates = Vec::new();
                for s in &batch.sources {
                    *formats.entry(format!("{:?}", s.format)).or_insert(0usize) += 1;
                    *kinds.entry(format!("{:?}", s.kind)).or_insert(0usize) += 1;
                    *readiness
                        .entry(format!("{:?}", s.capability.readiness))
                        .or_insert(0usize) += 1;
                    if !s.capability.script_slots.is_empty() {
                        script_sources += 1;
                    }
                    if s.capability.login_gate_hint {
                        login_sources += 1;
                    }
                    if s.declared_enabled {
                        enabled += 1;
                    }
                    if s.kind == ContentKind::Text {
                        novel_text += 1;
                    }
                    for slot in &s.capability.missing_core_slots {
                        *missing.entry(slot.clone()).or_insert(0usize) += 1;
                    }
                    if s.capability.readiness == Readiness::DeclarativeCandidate {
                        candidates.push(s.name.clone());
                    }
                }
                println!("== {path}");
                println!(
                    "accepted={} rejected={}",
                    batch.sources.len(),
                    batch.rejected.len()
                );
                println!("formats={formats:?}");
                println!("kinds={kinds:?} novel_text={novel_text}");
                println!("readiness={readiness:?}");
                println!(
                    "script_sources={script_sources} login_sources={login_sources} declared_enabled={enabled}"
                );
                println!("missing_core_slots={missing:?}");
                println!("declarative_candidates={}", candidates.len());
                for name in candidates.iter().take(12) {
                    println!("  candidate: {name}");
                }
                for r in batch.rejected.iter().take(8) {
                    println!("  rejected[{}] {:?}: {}", r.index, r.name, r.reason);
                }
            }
            Err(e) => println!("== {path}\nERROR: {e}"),
        }
    }
}
