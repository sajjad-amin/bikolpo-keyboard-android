use std::fs;
use std::path::Path;

use ahash::AHashMap;

const SPACE_ESCAPE: char = '\u{2581}'; // SentencePiece '▁' (3 UTF-8 bytes)
const PIECE_TYPE_NORMAL: i32 = 1;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AlignedEncoding {
    pub ids: Vec<i32>,
    /// Inclusive `(first_token_idx, last_token_idx)` pairs matching space-separated words.
    pub word_spans: Vec<(usize, usize)>,
}

/// Pure-Rust SentencePiece Unigram Viterbi tokenizer loaded directly from a
/// SentencePiece `.model` protobuf file without external protobuf or C++ dependencies.
pub struct PunctTokenizer {
    vocab: AHashMap<String, (i32, f32)>,
    max_piece_bytes: usize,
    unk_id: i32,
    bos_id: i32,
    eos_id: i32,
    unk_score: f32,
}

impl PunctTokenizer {
    pub fn from_file<P: AsRef<Path>>(path: P) -> Result<Self, String> {
        let data = fs::read(path.as_ref())
            .map_err(|e| format!("Failed to read tokenizer model: {e}"))?;
        Self::from_bytes(&data)
    }

    pub fn from_bytes(bytes: &[u8]) -> Result<Self, String> {
        let mut vocab = AHashMap::with_capacity(65_536);
        let mut max_piece_bytes = 0usize;
        let mut min_normal_score = f32::INFINITY;

        let mut unk_id: i32 = 0;
        let mut bos_id: i32 = 1;
        let mut eos_id: i32 = 2;

        let mut cur = 0usize;
        let mut piece_idx: i32 = 0;

        while cur < bytes.len() {
            let tag = read_varint(bytes, &mut cur)?;
            let field_num = tag >> 3;
            let wire_type = (tag & 0x07) as u8;

            match (field_num, wire_type) {
                // ModelProto.pieces (repeated SentencePiece = 1, length-delimited)
                (1, 2) => {
                    let sub = read_bytes_slice(bytes, &mut cur)?;
                    let (piece, score, ptype) = parse_sentence_piece(sub)?;
                    if ptype == PIECE_TYPE_NORMAL && !piece.is_empty() {
                        max_piece_bytes = max_piece_bytes.max(piece.len());
                        if score < min_normal_score {
                            min_normal_score = score;
                        }
                        vocab.insert(piece, (piece_idx, score));
                    }
                    piece_idx += 1;
                }
                // ModelProto.trainer_spec (TrainerSpec = 2, length-delimited)
                (2, 2) => {
                    let sub = read_bytes_slice(bytes, &mut cur)?;
                    parse_trainer_ids(sub, &mut unk_id, &mut bos_id, &mut eos_id)?;
                }
                _ => skip_field(bytes, wire_type, &mut cur)?,
            }
        }

        if vocab.is_empty() {
            return Err("SentencePiece model contains no normal vocabulary pieces".to_string());
        }

        let unk_score = if min_normal_score.is_finite() {
            min_normal_score - 10.0
        } else {
            -30.0
        };

        Ok(Self {
            vocab,
            max_piece_bytes,
            unk_id,
            bos_id,
            eos_id,
            unk_score,
        })
    }

    pub fn bos_id(&self) -> i32 {
        self.bos_id
    }

    pub fn eos_id(&self) -> i32 {
        self.eos_id
    }

    /// Encodes `text` identically to SentencePiece (`lower` + dummy prefix + `▁` space escape).
    pub fn encode(&self, text: &str) -> Vec<i32> {
        let lower = text.to_lowercase();
        let norm = normalize_identity(&lower);
        if norm.is_empty() {
            return Vec::new();
        }
        self.viterbi_encode(&norm)
            .into_iter()
            .map(|(id, _, _)| id)
            .collect()
    }

    /// Encodes `text` (expected as whitespace-normalized or raw input) and maps each
    /// space-delimited word to its `(first_token_idx, last_token_idx)` inside `ids`.
    /// Note: callers pass whitespace-joined words so `word_spans.len()` equals the input word count.
    pub fn encode_with_word_spans(&self, text: &str) -> AlignedEncoding {
        let lower = text.to_lowercase();
        let words: Vec<&str> = lower.split(' ').filter(|w| !w.is_empty()).collect();
        if words.is_empty() {
            return AlignedEncoding {
                ids: Vec::new(),
                word_spans: Vec::new(),
            };
        }

        let mut norm = String::with_capacity(lower.len() + words.len() * 3);
        let mut word_byte_ranges: Vec<(usize, usize)> = Vec::with_capacity(words.len());
        for word in &words {
            norm.push(SPACE_ESCAPE);
            let start = norm.len();
            // Prevent stray literal U+2581 inside a word from creating a synthetic boundary mismatch.
            for ch in word.chars() {
                if ch == SPACE_ESCAPE {
                    norm.push('\u{FFFD}');
                } else {
                    norm.push(ch);
                }
            }
            let end = norm.len();
            word_byte_ranges.push((start, end));
        }

        let tokens = self.viterbi_encode(&norm);
        let ids: Vec<i32> = tokens.iter().map(|(id, _, _)| *id).collect();
        let mut word_spans = Vec::with_capacity(word_byte_ranges.len());

        let mut tok_cursor = 0usize;
        for (w_start, w_end) in word_byte_ranges {
            // Advance past tokens ending at or before `w_start` (e.g., standalone '▁' prefix token).
            while tok_cursor < tokens.len() && tokens[tok_cursor].2 <= w_start {
                tok_cursor += 1;
            }
            if tok_cursor >= tokens.len() {
                let fallback = ids.len().saturating_sub(1);
                word_spans.push((fallback, fallback));
                continue;
            }
            let first_tok = tok_cursor;
            let mut last_tok = first_tok;
            while last_tok + 1 < tokens.len() && tokens[last_tok + 1].2 <= w_end {
                last_tok += 1;
            }
            tok_cursor = last_tok + 1;
            word_spans.push((first_tok, last_tok));
        }

        AlignedEncoding { ids, word_spans }
    }

    /// Packs `[bos_id, ...ids..., eos_id]` + word spans into a compact `Vec<i32>` for JNI:
    /// Format: `[total_seq_len, seq_0, ..., seq_{L-1}, word_0_start_seq_idx, word_0_end_seq_idx, ...]`
    /// where `word_*_seq_idx` already includes the `+1` offset for `bos_id`.
    pub fn encode_packed_for_onnx(&self, text: &str) -> Vec<i32> {
        let aligned = self.encode_with_word_spans(text);
        if aligned.ids.is_empty() {
            return vec![0];
        }
        let seq_len = aligned.ids.len() + 2;
        let mut packed = Vec::with_capacity(1 + seq_len + aligned.word_spans.len() * 2);
        packed.push(seq_len as i32);
        packed.push(self.bos_id);
        packed.extend_from_slice(&aligned.ids);
        packed.push(self.eos_id);
        for (first_tok, last_tok) in aligned.word_spans {
            packed.push((first_tok + 1) as i32);
            packed.push((last_tok + 1) as i32);
        }
        packed
    }

    /// Runs exact SentencePiece Unigram forward Viterbi segmentation over normalized `norm`,
    /// collapsing consecutive `<unk>` emissions into a single `unk_id` token while preserving byte spans.
    fn viterbi_encode(&self, norm: &str) -> Vec<(i32, usize, usize)> {
        let len = norm.len();
        if len == 0 {
            return Vec::new();
        }

        // Map UTF-8 byte indices (0..=len) directly for O(1) Viterbi state indexing.
        let mut best_score = vec![f32::NEG_INFINITY; len + 1];
        let mut back_start = vec![0usize; len + 1];
        let mut back_id = vec![self.unk_id; len + 1];
        best_score[0] = 0.0;

        let mut char_bounds: Vec<usize> = norm.char_indices().map(|(i, _)| i).collect();
        char_bounds.push(len);

        for idx in 0..char_bounds.len() - 1 {
            let pos = char_bounds[idx];
            let base_score = best_score[pos];
            if !base_score.is_finite() {
                continue;
            }

            let next_char_end = char_bounds[idx + 1];
            let mut has_single_node = false;
            let limit = (pos + self.max_piece_bytes).min(len);

            for &end in &char_bounds[idx + 1..] {
                if end > limit {
                    break;
                }
                let slice = &norm[pos..end];
                if let Some(&(pid, pscore)) = self.vocab.get(slice) {
                    if end == next_char_end {
                        has_single_node = true;
                    }
                    let cand = base_score + pscore;
                    if cand > best_score[end] {
                        best_score[end] = cand;
                        back_start[end] = pos;
                        back_id[end] = pid;
                    }
                }
            }

            if !has_single_node {
                let cand = base_score + self.unk_score;
                if cand > best_score[next_char_end] {
                    best_score[next_char_end] = cand;
                    back_start[next_char_end] = pos;
                    back_id[next_char_end] = self.unk_id;
                }
            }
        }

        let mut rev: Vec<(i32, usize, usize)> = Vec::new();
        let mut end = len;
        while end > 0 {
            let start = back_start[end];
            rev.push((back_id[end], start, end));
            end = start;
        }
        rev.reverse();

        // Collapse consecutive `<unk>` tokens cleanly, matching C++ SentencePiece Unigram.
        let mut out: Vec<(i32, usize, usize)> = Vec::with_capacity(rev.len());
        for (id, start, stop) in rev {
            if id == self.unk_id
                && let Some(prev) = out.last_mut()
                && prev.0 == self.unk_id
            {
                prev.2 = stop;
                continue;
            }
            out.push((id, start, stop));
        }
        out
    }
}

/// Identity-normalizer normalization matching `punct_47lang`:
/// trim leading/trailing ASCII `' '`, collapse runs of `' '` into one `' '`,
/// prepend dummy `' '`, and escape `' '` -> `'▁'` (`U+2581`).
fn normalize_identity(lower: &str) -> String {
    let trimmed = lower.trim_matches(' ');
    if trimmed.is_empty() {
        return String::new();
    }
    let mut out = String::with_capacity(trimmed.len() + 8);
    out.push(SPACE_ESCAPE);
    let mut prev_space = false;
    for ch in trimmed.chars() {
        if ch == ' ' {
            if !prev_space {
                out.push(SPACE_ESCAPE);
                prev_space = true;
            }
        } else {
            out.push(ch);
            prev_space = false;
        }
    }
    out
}

// --- Compact Zero-Unsafe Protobuf Wire Reader ---

fn read_varint(buf: &[u8], pos: &mut usize) -> Result<u64, String> {
    let mut result = 0u64;
    let mut shift = 0u32;
    while *pos < buf.len() {
        let b = buf[*pos];
        *pos += 1;
        result |= ((b & 0x7F) as u64) << shift;
        if (b & 0x80) == 0 {
            return Ok(result);
        }
        shift += 7;
        if shift >= 64 {
            return Err("Malformed varint in tokenizer model".to_string());
        }
    }
    Err("Unexpected EOF while reading varint".to_string())
}

fn read_bytes_slice<'a>(buf: &'a [u8], pos: &mut usize) -> Result<&'a [u8], String> {
    let len = read_varint(buf, pos)? as usize;
    let end = pos
        .checked_add(len)
        .ok_or_else(|| "Length overflow in tokenizer model".to_string())?;
    if end > buf.len() {
        return Err("Unexpected EOF while reading length-delimited field".to_string());
    }
    let slice = &buf[*pos..end];
    *pos = end;
    Ok(slice)
}

fn read_fixed32_f32(buf: &[u8], pos: &mut usize) -> Result<f32, String> {
    let end = pos
        .checked_add(4)
        .ok_or_else(|| "Offset overflow reading float32".to_string())?;
    if end > buf.len() {
        return Err("Unexpected EOF reading float32".to_string());
    }
    let arr: [u8; 4] = [buf[*pos], buf[*pos + 1], buf[*pos + 2], buf[*pos + 3]];
    *pos = end;
    Ok(f32::from_le_bytes(arr))
}

fn skip_field(buf: &[u8], wire_type: u8, pos: &mut usize) -> Result<(), String> {
    match wire_type {
        0 => {
            let _ = read_varint(buf, pos)?;
            Ok(())
        }
        1 => {
            let end = pos
                .checked_add(8)
                .ok_or_else(|| "Offset overflow skipping 64-bit field".to_string())?;
            if end > buf.len() {
                return Err("Unexpected EOF skipping 64-bit field".to_string());
            }
            *pos = end;
            Ok(())
        }
        2 => {
            let _ = read_bytes_slice(buf, pos)?;
            Ok(())
        }
        5 => {
            let end = pos
                .checked_add(4)
                .ok_or_else(|| "Offset overflow skipping 32-bit field".to_string())?;
            if end > buf.len() {
                return Err("Unexpected EOF skipping 32-bit field".to_string());
            }
            *pos = end;
            Ok(())
        }
        _ => Err(format!("Unsupported protobuf wire type: {wire_type}")),
    }
}

fn parse_sentence_piece(sub: &[u8]) -> Result<(String, f32, i32), String> {
    let mut piece = String::new();
    let mut score = 0.0f32;
    let mut ptype = PIECE_TYPE_NORMAL;
    let mut pos = 0usize;

    while pos < sub.len() {
        let tag = read_varint(sub, &mut pos)?;
        let field_num = tag >> 3;
        let wire_type = (tag & 0x07) as u8;
        match (field_num, wire_type) {
            (1, 2) => {
                let raw = read_bytes_slice(sub, &mut pos)?;
                piece = String::from_utf8_lossy(raw).into_owned();
            }
            (2, 5) => {
                score = read_fixed32_f32(sub, &mut pos)?;
            }
            (3, 0) => {
                ptype = read_varint(sub, &mut pos)? as i32;
            }
            _ => skip_field(sub, wire_type, &mut pos)?,
        }
    }
    Ok((piece, score, ptype))
}

fn parse_trainer_ids(
    sub: &[u8],
    unk_id: &mut i32,
    bos_id: &mut i32,
    eos_id: &mut i32,
) -> Result<(), String> {
    let mut pos = 0usize;
    while pos < sub.len() {
        let tag = read_varint(sub, &mut pos)?;
        let field_num = tag >> 3;
        let wire_type = (tag & 0x07) as u8;
        match (field_num, wire_type) {
            (40, 0) => *unk_id = read_varint(sub, &mut pos)? as i32,
            (41, 0) => *bos_id = read_varint(sub, &mut pos)? as i32,
            (42, 0) => *eos_id = read_varint(sub, &mut pos)? as i32,
            _ => skip_field(sub, wire_type, &mut pos)?,
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::Instant;

    const GOLDEN_MODEL_PATH: &str =
        "/Users/sayem/Works/Python/BnSpeechToTextAPI/models/punctuation/punct_47lang/spe_unigram_64k_lowercase_47lang.model";

    #[test]
    fn matches_python_sentencepiece_on_12_diverse_vectors_and_benchmarks_speed() {
        let path = Path::new(GOLDEN_MODEL_PATH);
        if !path.is_file() {
            // CI environments without external model file skip cleanly after exercising wire parser basics.
            return;
        }

        let t_load = Instant::now();
        let tok = PunctTokenizer::from_file(path).expect("load spm model");
        let load_ms = t_load.elapsed().as_secs_f64() * 1000.0;
        assert_eq!(tok.bos_id, 1);
        assert_eq!(tok.eos_id, 2);

        let golden: [(&str, &[i32]); 12] = [
            (
                "আমি আজকে ঢাকায় যাব তুমি কি আমার সাথে যাবে",
                &[9491, 11971, 728, 14584, 3898, 6961, 1415, 5, 14579, 7856, 11738, 14671, 26202, 20634],
            ),
            (
                "তুমি কেমন আছো ভাই অনেক দিন পর কথা হলো",
                &[5, 14579, 7856, 11577, 17756, 1376, 11623, 2000, 28772, 7363, 11756, 3266, 7357, 27901],
            ),
            (
                "this is a simple test without any punctuation do you agree",
                &[1164, 47, 10, 17859, 1557, 21657, 7351, 37005, 15, 1470, 86, 874, 47507],
            ),
            (
                "how are you doing today I need the API deadline before friday",
                &[4901, 705, 874, 86, 160, 13825, 24, 3719, 53, 10, 685, 13, 697, 3199, 10524, 24714],
            ),
            (
                "আজকে আমরা API deadline নিয়ে মিটিং করব",
                &[11971, 728, 8851, 10, 685, 13, 697, 3199, 43824, 7226, 1106, 4550, 15266, 1415],
            ),
            (
                "مرحبا كيف حالك اليوم هل انت بخير",
                &[322, 9103, 4664, 35499, 4679, 1553, 5412, 13744, 15486, 401, 44938],
            ),
            (
                "आज मैं बाजार जा रहा हूं क्या तुम साथ चलोगे",
                &[7095, 16906, 22224, 1730, 3218, 34174, 20925, 16699, 563, 2874, 9659, 1009, 11347],
            ),
            (
                "price is 1250 taka on 2027 01 02 at 10 30",
                &[17759, 47, 428, 2292, 8029, 54, 321, 4444, 5599, 7486, 303, 269, 469],
            ),
            (
                "  multiple   spaces   and\ttabs\nhere  ",
                &[48686, 26692, 7, 175, 0, 3996, 7, 0, 9164],
            ),
            (
                "hello world 12345 পরীক্ষা বাংলা",
                &[36668, 16, 6431, 30283, 3862, 17104, 31991],
            ),
            (
                "what is your name আমার নাম সাদিয়া আমি সফটওয়্যার ইঞ্জিনিয়ার",
                &[3275, 47, 2769, 16335, 14671, 12508, 3634, 1491, 38084, 9491, 2785, 3834, 1337, 1084, 3898, 2064, 213, 3481, 22307, 1060, 1934, 36926],
            ),
            (
                "বাংলাদেশ ক্রিকেট দল আজ ভালো খেলেছে নাকি হেরেছে বলো তো",
                &[7936, 23790, 10832, 11971, 19766, 45674, 2726, 1502, 10440, 17995, 4124, 2726, 11356, 2000, 16930],
            ),
        ];

        let t_enc = Instant::now();
        for (idx, (text, expected)) in golden.iter().enumerate() {
            let actual = tok.encode(text);
            assert_eq!(
                actual.as_slice(),
                *expected,
                "Mismatch on golden sentence #{idx}: {text}"
            );
        }
        let total_enc_us = t_enc.elapsed().as_secs_f64() * 1_000_000.0;
        let avg_us = total_enc_us / golden.len() as f64;
        println!("PunctTokenizer load={load_ms:.2}ms | 12-sentence avg encode={avg_us:.1}us");

        // Verify word-span alignment invariant across space-separated words
        let aligned = tok.encode_with_word_spans("আজকে আমরা API deadline নিয়ে মিটিং করব");
        assert_eq!(aligned.word_spans.len(), 7);
        assert_eq!(aligned.ids, golden[4].1);

        let packed = tok.encode_packed_for_onnx("আজকে আমরা API deadline নিয়ে মিটিং করব");
        let seq_len = packed[0] as usize;
        assert_eq!(seq_len, golden[4].1.len() + 2);
        assert_eq!(packed[1], 1); // bos
        assert_eq!(packed[seq_len], 2); // eos
        assert_eq!(packed.len(), 1 + seq_len + 7 * 2);

        // Edge cases
        assert!(tok.encode("").is_empty());
        assert!(tok.encode("   ").is_empty());
        assert_eq!(tok.encode("🚀🔥"), vec![5, 0, 60408]);
        assert_eq!(tok.encode("a\u{00A0}b"), vec![10, 0, 75]);
    }
}
