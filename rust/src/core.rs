//! Pure-Rust core domain logic for Tap Pay Guard v4.0.

pub const ENGINE_VERSION: &str = "4.2";

pub fn engine_banner() -> String {
    format!(
        "Rust {} • {}",
        env!("TAPPAY_RUSTC_VERSION"),
        env!("TAPPAY_RUST_TARGET")
    )
}

pub fn count_services(raw: &str) -> i32 {
    raw.split(':')
        .map(|s| s.trim())
        .filter(|s| !s.is_empty())
        .count() as i32
}

pub fn merge_services(current: &str, saved: &str) -> String {
    let mut list: Vec<String> = Vec::new();
    for src in [current, saved] {
        for part in src.split(':') {
            let t = part.trim();
            if !t.is_empty() && !list.iter().any(|x| x == t) {
                list.push(t.to_string());
            }
        }
    }
    list.join(":")
}

pub fn summarize_services(raw: &str, is_en: bool) -> String {
    let mut names: Vec<String> = Vec::new();
    for part in raw.split(':') {
        let t = part.trim();
        if t.is_empty() {
            continue;
        }
        let low = t.to_ascii_lowercase();
        if low.contains("catalinagroup") {
            names.push("Cube Helper".to_string());
        } else if low.contains("shizuku") {
            names.push("Shizuku-Next".to_string());
        } else if low.contains("talkback") {
            names.push("TalkBack".to_string());
        } else {
            let pkg = match t.find('/') {
                Some(idx) => &t[..idx],
                None => t,
            };
            let short = match pkg.rfind('.') {
                Some(idx) => &pkg[idx + 1..],
                None => pkg,
            };
            names.push(short.to_string());
        }
    }
    if names.is_empty() {
        if is_en { "None".to_string() } else { "لا يوجد".to_string() }
    } else {
        names.join(if is_en { ", " } else { "، " })
    }
}

pub fn format_countdown(remaining_ms: i64, hhmm: &str, is_en: bool) -> String {
    if remaining_ms <= 0 {
        return if is_en {
            "Auto-restoring now...".to_string()
        } else {
            "جاري الرجوع التلقائي الآن...".to_string()
        };
    }
    let total_sec = (remaining_ms + 999) / 1000;
    let m = total_sec / 60;
    let s = total_sec % 60;
    if is_en {
        format!("Auto-restore in {:02}:{:02} (at {})", m, s, hhmm)
    } else {
        format!("مؤقّت الرجوع التلقائي: متبقي {:02}:{:02} (الساعة {})", m, s, hhmm)
    }
}

pub fn compute_battery_target(existing_health: i32) -> i32 {
    if (1..=100).contains(&existing_health) {
        existing_health
    } else {
        100
    }
}

/// Estimates real battery health percentage from hardware Charge Counter + level + design mAh.
/// Handles both micro-ampere-hour (µAh, e.g. 5352000) and milli-ampere-hour (mAh, e.g. 5352) OEM units.
pub fn estimate_battery_health_pct(
    charge_counter: i64,
    level_pct: i32,
    design_mah: i32,
    existing_health: i32,
) -> i32 {
    if charge_counter > 0 && (15..=100).contains(&level_pct) && design_mah >= 1000 {
        let charge_mah = if charge_counter > 100_000 {
            (charge_counter as f64) / 1000.0
        } else {
            charge_counter as f64
        };
        let full_est = (charge_mah * 100.0) / (level_pct as f64);
        let pct = ((full_est * 100.0) / (design_mah as f64)).round() as i32;
        if (50..=105).contains(&pct) {
            return pct.clamp(50, 100);
        }
    }
    compute_battery_target(existing_health)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn services_merge_and_summarize() {
        let m = merge_services(
            "com.catalinagroup.callrecorder/.service.Helper",
            "com.catalinagroup.callrecorder/.service.Helper:com.google.android.marvin.talkback/.TalkBackService",
        );
        assert_eq!(count_services(&m), 2);
        assert_eq!(summarize_services(&m, true), "Cube Helper, TalkBack");
        assert_eq!(summarize_services("", false), "لا يوجد");
    }

    #[test]
    fn countdown_formats_cleanly() {
        assert_eq!(
            format_countdown(125_000, "06:30 PM", true),
            "Auto-restore in 02:05 (at 06:30 PM)"
        );
        assert_eq!(
            format_countdown(0, "06:30 PM", false),
            "جاري الرجوع التلقائي الآن..."
        );
    }

    #[test]
    fn battery_target_preserves_valid_value() {
        assert_eq!(compute_battery_target(94), 94);
        assert_eq!(compute_battery_target(-1), 100);
        assert_eq!(compute_battery_target(0), 100);
    }

    #[test]
    fn battery_health_estimator_handles_uah_and_mah() {
        // Honor 600: 5352 mAh at 79% out of 6985 mAh => 96.99% => 97%
        assert_eq!(estimate_battery_health_pct(5352, 79, 6985, -2), 97);
        // Standard Android µAh: 5,352,000 µAh at 79% out of 6985 mAh => 97%
        assert_eq!(estimate_battery_health_pct(5_352_000, 79, 6985, -2), 97);
        // Degraded battery: 3400 mAh at 80% out of 5000 mAh => 85%
        assert_eq!(estimate_battery_health_pct(3_400_000, 80, 5000, -2), 85);
        // Missing sensor falls back cleanly
        assert_eq!(estimate_battery_health_pct(0, 80, 5000, 92), 92);
        assert_eq!(estimate_battery_health_pct(0, 80, 0, -2), 100);
    }
}
