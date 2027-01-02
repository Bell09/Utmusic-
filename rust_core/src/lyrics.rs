#[derive(Debug, Clone, uniffi::Record)]
pub struct ParsedLyricLine {
    pub time_ms: i64,
    pub end_time_ms: i64,
    pub text: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ParsedLyricsResult {
    pub offset_ms: i64,
    pub lines: Vec<ParsedLyricLine>,
}

fn parse_timestamp_ms(tag: &str) -> Option<i64> {
    let inner = tag.trim();
    let (min_str, rest) = inner.split_once(':')?;
    let mins: i64 = min_str.trim().parse().ok()?;
    let (sec_str, frac_str) = match rest.split_once('.') {
        Some((s, f)) => (s, f),
        None => (rest, "0"),
    };
    let secs: i64 = sec_str.trim().parse().ok()?;
    let frac_clean: String = frac_str.chars().take_while(|c| c.is_ascii_digit()).collect();
    let frac_ms: i64 = match frac_clean.len() {
        0 => 0,
        1 => frac_clean.parse::<i64>().ok()? * 100,
        2 => frac_clean.parse::<i64>().ok()? * 10,
        _ => frac_clean[..3].parse::<i64>().ok()?,
    };
    Some(mins * 60_000 + secs * 1_000 + frac_ms)
}

#[uniffi::export]
pub fn parse_lrc_lyrics(raw_lrc: String) -> ParsedLyricsResult {
    let mut offset_ms: i64 = 0;
    let mut lines: Vec<ParsedLyricLine> = Vec::new();

    for raw_line in raw_lrc.lines() {
        let mut cursor = raw_line.trim();
        if cursor.is_empty() {
            continue;
        }

        let mut timestamps: Vec<i64> = Vec::new();
        while cursor.starts_with('[') {
            let Some(close_idx) = cursor.find(']') else {
                break;
            };
            let tag = &cursor[1..close_idx];
            if let Some(val) = tag.strip_prefix("offset:") {
                if let Ok(parsed) = val.trim().parse::<i64>() {
                    offset_ms = parsed;
                }
            } else if let Some(ts) = parse_timestamp_ms(tag) {
                timestamps.push(ts);
            }
            cursor = cursor[close_idx + 1..].trim_start();
        }

        let text = cursor.trim();
        if timestamps.is_empty() || text.is_empty() {
            continue;
        }
        for ts in timestamps {
            lines.push(ParsedLyricLine {
                time_ms: ts,
                end_time_ms: ts,
                text: text.to_string(),
            });
        }
    }

    if offset_ms != 0 {
        for line in &mut lines {
            line.time_ms = (line.time_ms - offset_ms).max(0);
        }
    }

    lines.sort_by_key(|l| l.time_ms);

    // Populate clean end_time_ms bounds with no overlap.
    for i in 0..lines.len() {
        let next_start = lines.get(i + 1).map(|n| n.time_ms);
        lines[i].end_time_ms = match next_start {
            Some(ns) if ns > lines[i].time_ms => ns,
            _ => lines[i].time_ms + 3_500,
        };
    }

    ParsedLyricsResult { offset_ms, lines }
}
