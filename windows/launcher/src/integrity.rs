//! Independent of the PowerShell worker: authenticate executable inputs before starting it.
use ring::signature::{UnparsedPublicKey, ED25519};
use serde::Deserialize;
use serde_json::{json, Value};
use sha2::{Digest, Sha256};
use std::{collections::BTreeMap, fs, io, path::Path};

type Result<T> = std::result::Result<T, String>;
const PUBLIC: &str = include_str!("../../../release-ed25519.pub");
const RELEASE: &str = include_str!("../../../release.json");
const REQUIRED: &[&str] = &[
    "游戏管理.exe", "GameManager.ps1", "ManagerWorker.ps1", "GameOutput.cs",
    "MSVCP140.dll", "VCRUNTIME140.dll", "VCRUNTIME140_1.dll",
    "release.json", "touchHLE/touchHLE.exe", "touchHLE/touchHLE_default_options.txt",
];

#[derive(Deserialize)]
struct Manifest {
    format: u32,
    kind: String,
    tag: String,
    files: BTreeMap<String, String>,
}

fn manifest(root: &Path) -> Result<Manifest> {
    let bytes = fs::read(root.join("release-files.json")).map_err(|_| "缺少或无法读取发行清单")?;
    let sig = fs::read(root.join("release-files.sig")).map_err(|_| "缺少或无法读取发行签名")?;
    let key = PUBLIC.trim().as_bytes().chunks_exact(2)
        .map(|pair| u8::from_str_radix(std::str::from_utf8(pair).unwrap(), 16).unwrap())
        .collect::<Vec<_>>();
    UnparsedPublicKey::new(&ED25519, key)
        .verify(&bytes, &sig)
        .map_err(|_| "发行清单的 Ed25519 签名无效")?;
    let doc: Manifest = serde_json::from_slice(&bytes).map_err(|_| "发行清单格式异常")?;
    let release: Value = serde_json::from_str(RELEASE).unwrap();
    let ipa = format!("zombie_farm_ipa/{}", release["ipa"]["name"].as_str().unwrap());
    if doc.kind != "zfr-windows" || doc.format != 1 || release["tag"] != doc.tag
        || REQUIRED.iter().any(|&path| !doc.files.contains_key(path))
        || doc.files.get(&ipa).map(String::as_str) != release["ipa"]["sha256"].as_str()
    {
        return Err("发行清单与当前管理器版本不匹配".into());
    }
    Ok(doc)
}

fn hash(path: &Path) -> io::Result<String> {
    let mut file = fs::File::open(path)?;
    let mut digest = Sha256::new();
    io::copy(&mut file, &mut digest)?;
    Ok(format!("{:x}", digest.finalize()))
}

pub fn preflight(root: &Path) -> Result<()> {
    let doc = manifest(root)?;
    // RepositoryPaths.ps1 is executable configuration for a source checkout only.
    if root.join("RepositoryPaths.ps1").try_exists().unwrap_or(true) {
        return Err("发行目录中发现额外的开发脚本 RepositoryPaths.ps1".into());
    }
    let exe = std::env::current_exe().map_err(|e| e.to_string())?;
    for &name in REQUIRED {
        if !(name.ends_with(".ps1") || name.ends_with(".cs") || name.ends_with(".dll") || name == "游戏管理.exe") {
            continue;
        }
        let path = if name == "游戏管理.exe" { exe.clone() } else { root.join(name) };
        if hash(&path).ok().as_ref() != doc.files.get(name) {
            return Err(format!("{name} 缺失、无法读取或与签名清单不符"));
        }
    }
    Ok(())
}

pub fn report(root: &Path) -> Result<Value> {
    let doc = manifest(root)?;
    let mut rows = Vec::new();
    for (name, expected) in doc.files {
        let path = root.join(&name);
        let (state, actual) = match hash(&path) {
            Ok(value) => (if value == expected { "ok" } else { "bad" }, Some(value)),
            Err(e) if e.kind() == io::ErrorKind::NotFound => ("missing", None),
            Err(_) => ("unreadable", None),
        };
        let label = match name.as_str() {
            "touchHLE/touchHLE.exe" => "touchHLE.exe",
            s if s.starts_with("zombie_farm_ipa/") => "内置游戏 IPA",
            s => s,
        };
        rows.push(json!({"Name": label, "Path": path, "State": state, "Expected": expected, "Actual": actual}));
    }
    rows.sort_by_key(|row| match row["Name"].as_str().unwrap() {
        "touchHLE.exe" => 0, "内置游戏 IPA" => 1, "游戏管理.exe" => 2, _ => 3,
    });
    Ok(Value::Array(rows))
}
