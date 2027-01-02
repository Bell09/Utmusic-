#[derive(Debug, Clone, uniffi::Record)]
pub struct SearchEntry {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub album: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SearchMatch {
    pub id: String,
    pub score: f32,
}

fn fuzzy_subsequence_score(query: &str, candidate: &str) -> f32 {
    if query.is_empty() || candidate.is_empty() {
        return 0.0;
    }
    if candidate == query {
        return 100.0;
    }
    if candidate.starts_with(query) {
        return 85.0 + (query.len() as f32 / candidate.len() as f32) * 10.0;
    }
    if let Some(pos) = candidate.find(query) {
        let boundary_bonus = if pos == 0
            || candidate
                .as_bytes()
                .get(pos - 1)
                .map(|b| !b.is_ascii_alphanumeric())
                .unwrap_or(false)
        {
            12.0
        } else {
            0.0
        };
        return 62.0 + boundary_bonus - (pos as f32 * 0.25).min(15.0);
    }

    // Subsequence match with consecutive-char bonus.
    let q_chars: Vec<char> = query.chars().collect();
    let mut qi = 0;
    let mut streak = 0;
    let mut score = 0.0;
    for ch in candidate.chars() {
        if qi < q_chars.len() && ch == q_chars[qi] {
            qi += 1;
            streak += 1;
            score += 4.0 + (streak as f32 * 2.0);
        } else {
            streak = 0;
        }
    }
    if qi == q_chars.len() {
        (score / q_chars.len() as f32 * 4.5).min(58.0)
    } else {
        0.0
    }
}

#[uniffi::export]
pub fn rank_tracks_fuzzy(query: String, entries: Vec<SearchEntry>, limit: u32) -> Vec<SearchMatch> {
    let q = query.trim().to_lowercase();
    if q.is_empty() || entries.is_empty() || limit == 0 {
        return Vec::new();
    }

    let tokens: Vec<&str> = q.split_whitespace().collect();
    let mut ranked: Vec<SearchMatch> = Vec::new();

    for entry in entries {
        let title_l = entry.title.to_lowercase();
        let artist_l = entry.artist.to_lowercase();
        let album_l = entry.album.to_lowercase();

        let mut total = 0.0_f32;
        let mut all_matched = true;
        for token in &tokens {
            let best = (fuzzy_subsequence_score(token, &title_l) * 1.35)
                .max(fuzzy_subsequence_score(token, &artist_l) * 1.15)
                .max(fuzzy_subsequence_score(token, &album_l) * 0.85);
            if best <= 0.0 {
                all_matched = false;
                break;
            }
            total += best;
        }

        if all_matched && total > 0.0 {
            ranked.push(SearchMatch {
                id: entry.id,
                score: total / tokens.len() as f32,
            });
        }
    }

    ranked.sort_by(|a, b| {
        b.score
            .partial_cmp(&a.score)
            .unwrap_or(std::cmp::Ordering::Equal)
    });
    ranked.truncate(limit as usize);
    ranked
}
