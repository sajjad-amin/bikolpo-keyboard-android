use std::collections::HashMap;
use std::path::Path;
use std::sync::{Arc, Condvar, Mutex};
use std::thread::JoinHandle;

use crate::punct_tokenizer::PunctTokenizer;

const MAX_SEQ_LEN: usize = 128;
const BERT_DIM: usize = 512;
const BERT_HEADS: usize = 8;
const BERT_HEAD_DIM: usize = 64;
const BERT_FFN: usize = 2048;
const BERT_LN_EPS: f32 = 1e-12;

const DEC_DIM: usize = 516;
const DEC_HEADS: usize = 4;
const DEC_HEAD_DIM: usize = 129;
const DEC_FFN: usize = 2048;
const DEC_LN_EPS: f32 = 1e-5;

/// Exact `post_labels` order from `punct_47lang/config.yaml`.
const POST_LABELS: [&str; 16] = [
    "",     // 0: <NULL>
    ".",    // 1
    ",",    // 2
    "?",    // 3
    "？",   // 4
    "，",   // 5
    "。",   // 6
    "、",   // 7
    "・",   // 8
    "।",    // 9
    "؟",    // 10
    "،",    // 11
    ";",    // 12
    "።",    // 13
    "፣",    // 14
    "፧",    // 15
];

// --- Minimal zero-dependency ONNX TensorProto extractor ---

struct RawOnnxTensor {
    dims: Vec<usize>,
    data_type: i32,
    raw_data: Vec<u8>,
    float_data: Vec<f32>,
    int32_data: Vec<i32>,
    int64_data: Vec<i64>,
}

impl RawOnnxTensor {
    fn as_f32_vec(&self) -> Result<Vec<f32>, String> {
        if !self.float_data.is_empty() {
            return Ok(self.float_data.clone());
        }
        if self.data_type == 1 && self.raw_data.len().is_multiple_of(4) {
            let mut out = Vec::with_capacity(self.raw_data.len() / 4);
            for &c in self.raw_data.as_chunks::<4>().0 {
                out.push(f32::from_le_bytes(c));
            }
            return Ok(out);
        }
        Err("Tensor is not float32".to_string())
    }

    fn as_u8_vec(&self) -> Result<Vec<u8>, String> {
        if !self.raw_data.is_empty() && self.data_type == 2 {
            return Ok(self.raw_data.clone());
        }
        if !self.int32_data.is_empty() {
            return Ok(self.int32_data.iter().map(|&v| v as u8).collect());
        }
        Err("Tensor is not uint8".to_string())
    }

    fn as_i8_vec(&self) -> Result<Vec<i8>, String> {
        if !self.raw_data.is_empty() && self.data_type == 3 {
            return Ok(self.raw_data.iter().map(|&b| b as i8).collect());
        }
        if !self.int32_data.is_empty() {
            return Ok(self.int32_data.iter().map(|&v| v as i8).collect());
        }
        Err("Tensor is not int8".to_string())
    }

    fn as_scalar_f32(&self) -> Result<f32, String> {
        self.as_f32_vec()?
            .into_iter()
            .next()
            .ok_or_else(|| "Missing scalar float".to_string())
    }

    fn as_scalar_u8(&self) -> Result<u8, String> {
        self.as_u8_vec()?
            .into_iter()
            .next()
            .ok_or_else(|| "Missing scalar uint8".to_string())
    }

    fn as_i64_vec(&self) -> Result<Vec<i64>, String> {
        if !self.int64_data.is_empty() {
            return Ok(self.int64_data.clone());
        }
        if self.data_type == 7 && self.raw_data.len().is_multiple_of(8) {
            let mut out = Vec::with_capacity(self.raw_data.len() / 8);
            for &c in self.raw_data.as_chunks::<8>().0 {
                out.push(i64::from_le_bytes(c));
            }
            return Ok(out);
        }
        Err("Tensor is not int64".to_string())
    }
}

fn read_varint(buf: &[u8], pos: &mut usize) -> Result<u64, String> {
    let mut val = 0u64;
    let mut shift = 0u32;
    loop {
        if *pos >= buf.len() {
            return Err("Unexpected EOF in protobuf varint".to_string());
        }
        let b = buf[*pos];
        *pos += 1;
        val |= ((b & 0x7f) as u64) << shift;
        if (b & 0x80) == 0 {
            return Ok(val);
        }
        shift += 7;
        if shift >= 64 {
            return Err("Protobuf varint overflow".to_string());
        }
    }
}

fn skip_field(buf: &[u8], pos: &mut usize, wire_type: u64) -> Result<(), String> {
    match wire_type {
        0 => {
            read_varint(buf, pos)?;
        }
        1 => {
            *pos = pos
                .checked_add(8)
                .filter(|&p| p <= buf.len())
                .ok_or_else(|| "Unexpected EOF skipping 64-bit field".to_string())?;
        }
        2 => {
            let len = read_varint(buf, pos)? as usize;
            *pos = pos
                .checked_add(len)
                .filter(|&p| p <= buf.len())
                .ok_or_else(|| "Unexpected EOF skipping bytes field".to_string())?;
        }
        5 => {
            *pos = pos
                .checked_add(4)
                .filter(|&p| p <= buf.len())
                .ok_or_else(|| "Unexpected EOF skipping 32-bit field".to_string())?;
        }
        _ => return Err(format!("Unsupported protobuf wire type: {wire_type}")),
    }
    Ok(())
}

fn parse_tensor_proto(buf: &[u8]) -> Result<(String, RawOnnxTensor), String> {
    let mut pos = 0usize;
    let mut name = String::new();
    let mut tensor = RawOnnxTensor {
        dims: Vec::new(),
        data_type: 0,
        raw_data: Vec::new(),
        float_data: Vec::new(),
        int32_data: Vec::new(),
        int64_data: Vec::new(),
    };

    while pos < buf.len() {
        let tag = read_varint(buf, &mut pos)?;
        let field = tag >> 3;
        let wire = tag & 0x07;
        match (field, wire) {
            (1, 0) => tensor.dims.push(read_varint(buf, &mut pos)? as usize),
            (1, 2) => {
                let len = read_varint(buf, &mut pos)? as usize;
                let end = pos + len;
                if end > buf.len() {
                    return Err("Tensor dims overflow".to_string());
                }
                while pos < end {
                    tensor.dims.push(read_varint(buf, &mut pos)? as usize);
                }
            }
            (2, 0) => tensor.data_type = read_varint(buf, &mut pos)? as i32,
            (4, 5) => {
                if pos + 4 > buf.len() {
                    return Err("Tensor float32 EOF".to_string());
                }
                tensor.float_data.push(f32::from_le_bytes([
                    buf[pos],
                    buf[pos + 1],
                    buf[pos + 2],
                    buf[pos + 3],
                ]));
                pos += 4;
            }
            (4, 2) => {
                let len = read_varint(buf, &mut pos)? as usize;
                let end = pos + len;
                if end > buf.len() || !len.is_multiple_of(4) {
                    return Err("Tensor packed float32 invalid".to_string());
                }
                tensor.float_data.reserve(len / 4);
                while pos < end {
                    tensor.float_data.push(f32::from_le_bytes([
                        buf[pos],
                        buf[pos + 1],
                        buf[pos + 2],
                        buf[pos + 3],
                    ]));
                    pos += 4;
                }
            }
            (7, 0) => tensor.int64_data.push(read_varint(buf, &mut pos)? as i64),
            (7, 2) => {
                let len = read_varint(buf, &mut pos)? as usize;
                let end = pos + len;
                if end > buf.len() {
                    return Err("Tensor packed int64 EOF".to_string());
                }
                while pos < end {
                    tensor.int64_data.push(read_varint(buf, &mut pos)? as i64);
                }
            }
            (8, 2) => {
                let len = read_varint(buf, &mut pos)? as usize;
                let end = pos + len;
                if end > buf.len() {
                    return Err("Tensor name EOF".to_string());
                }
                name = std::str::from_utf8(&buf[pos..end])
                    .map_err(|e| format!("Invalid UTF-8 tensor name: {e}"))?
                    .to_string();
                pos = end;
            }
            (9, 2) => {
                let len = read_varint(buf, &mut pos)? as usize;
                let end = pos + len;
                if end > buf.len() {
                    return Err("Tensor raw_data EOF".to_string());
                }
                tensor.raw_data = buf[pos..end].to_vec();
                pos = end;
            }
            (5, 0) => tensor.int32_data.push(read_varint(buf, &mut pos)? as i32),
            (5, 2) => {
                let len = read_varint(buf, &mut pos)? as usize;
                let end = pos + len;
                if end > buf.len() {
                    return Err("Tensor packed int32 EOF".to_string());
                }
                while pos < end {
                    tensor.int32_data.push(read_varint(buf, &mut pos)? as i32);
                }
            }
            _ => skip_field(buf, &mut pos, wire)?,
        }
    }

    Ok((name, tensor))
}

fn parse_onnx_initializers(bytes: &[u8]) -> Result<HashMap<String, RawOnnxTensor>, String> {
    let mut graph_slice: Option<&[u8]> = None;
    let mut pos = 0usize;
    while pos < bytes.len() {
        let tag = read_varint(bytes, &mut pos)?;
        let field = tag >> 3;
        let wire = tag & 0x07;
        if field == 7 && wire == 2 {
            let len = read_varint(bytes, &mut pos)? as usize;
            let end = pos + len;
            if end > bytes.len() {
                return Err("ONNX GraphProto truncated".to_string());
            }
            graph_slice = Some(&bytes[pos..end]);
            pos = end;
        } else {
            skip_field(bytes, &mut pos, wire)?;
        }
    }

    let g = graph_slice.ok_or_else(|| "Missing GraphProto in ONNX model".to_string())?;
    let mut out = HashMap::new();
    let mut gpos = 0usize;
    while gpos < g.len() {
        let tag = read_varint(g, &mut gpos)?;
        let field = tag >> 3;
        let wire = tag & 0x07;
        if field == 5 && wire == 2 {
            let len = read_varint(g, &mut gpos)? as usize;
            let end = gpos + len;
            if end > g.len() {
                return Err("ONNX TensorProto truncated".to_string());
            }
            let (name, tensor) = parse_tensor_proto(&g[gpos..end])?;
            if !name.is_empty() {
                out.insert(name, tensor);
            }
            gpos = end;
        } else {
            skip_field(g, &mut gpos, wire)?;
        }
    }
    Ok(out)
}

// --- Quantized Tensor Primitives ---

struct QuantEmbedding {
    weight: Vec<u8>,
    scale: f32,
    zero_point: f32,
    rows: usize,
    dim: usize,
}

impl QuantEmbedding {
    fn take(map: &mut HashMap<String, RawOnnxTensor>, prefix: &str) -> Result<Self, String> {
        let w = map
            .remove(&format!("{prefix}.weight_quantized"))
            .ok_or_else(|| format!("Missing {prefix}.weight_quantized"))?;
        let s = map
            .remove(&format!("{prefix}.weight_scale"))
            .ok_or_else(|| format!("Missing {prefix}.weight_scale"))?;
        let zp = map
            .remove(&format!("{prefix}.weight_zero_point"))
            .ok_or_else(|| format!("Missing {prefix}.weight_zero_point"))?;
        if w.dims.len() != 2 {
            return Err(format!("Unexpected embedding dims for {prefix}"));
        }
        let rows = w.dims[0];
        let dim = w.dims[1];
        Ok(Self {
            weight: w.as_u8_vec()?,
            scale: s.as_scalar_f32()?,
            zero_point: zp.as_scalar_u8()? as f32,
            rows,
            dim,
        })
    }

    #[inline]
    fn accumulate_row(&self, idx: usize, dst: &mut [f32]) {
        if idx >= self.rows {
            return;
        }
        let row = &self.weight[idx * self.dim..(idx + 1) * self.dim];
        let scale = self.scale;
        let zp = self.zero_point;
        for (d, &q) in dst.iter_mut().zip(row.iter()) {
            *d += (q as f32 - zp) * scale;
        }
    }

    #[inline]
    fn write_row(&self, idx: usize, dst: &mut [f32]) {
        if idx >= self.rows {
            dst.fill(0.0);
            return;
        }
        let row = &self.weight[idx * self.dim..(idx + 1) * self.dim];
        let scale = self.scale;
        let zp = self.zero_point;
        for (d, &q) in dst.iter_mut().zip(row.iter()) {
            *d = (q as f32 - zp) * scale;
        }
    }
}

struct LayerNormWeights {
    weight: Vec<f32>,
    bias: Vec<f32>,
    dim: usize,
    eps: f32,
}

impl LayerNormWeights {
    fn take(
        map: &mut HashMap<String, RawOnnxTensor>,
        prefix: &str,
        eps: f32,
    ) -> Result<Self, String> {
        let w = map
            .remove(&format!("{prefix}.weight"))
            .ok_or_else(|| format!("Missing {prefix}.weight"))?
            .as_f32_vec()?;
        let b = map
            .remove(&format!("{prefix}.bias"))
            .ok_or_else(|| format!("Missing {prefix}.bias"))?
            .as_f32_vec()?;
        let dim = w.len();
        if b.len() != dim {
            return Err(format!("LayerNorm dim mismatch at {prefix}"));
        }
        Ok(Self {
            weight: w,
            bias: b,
            dim,
            eps,
        })
    }

    #[inline]
    fn forward_in_place(&self, data: &mut [f32], seq_len: usize) {
        let dim = self.dim;
        let inv_d = 1.0 / (dim as f32);
        for row in data[..seq_len * dim].chunks_exact_mut(dim) {
            let mut sum = 0.0f32;
            for &v in row.iter() {
                sum += v;
            }
            let mean = sum * inv_d;
            let mut var_sum = 0.0f32;
            for &v in row.iter() {
                let d = v - mean;
                var_sum += d * d;
            }
            let inv_std = 1.0 / (var_sum * inv_d + self.eps).sqrt();
            for ((x, &g), &b) in row.iter_mut().zip(self.weight.iter()).zip(self.bias.iter()) {
                *x = (*x - mean) * inv_std * g + b;
            }
        }
    }
}

struct QuantLinear {
    /// Stored transposed `[out_dim, k_pad]` (padded to 16 bytes) for contiguous SIMD dot products.
    w_t: Vec<i8>,
    w_sum: Vec<i32>,
    w_zp: Vec<i32>,
    w_scale: Vec<f32>,
    bias: Vec<f32>,
    in_dim: usize,
    k_pad: usize,
    out_dim: usize,
}

struct MatMulJob {
    linear: *const QuantLinear,
    a_s8: *const i8,
    a_row_sums: *const i32,
    a_scale: f32,
    a_zp_s: i32,
    rows: usize,
    out: *mut f32,
}

// SAFETY: Main thread blocks on `done_cvar` until the worker finishes `0..mid_m`,
// which is strictly disjoint from main thread's `mid_m..seq_len` slice and outlives only that wait.
unsafe impl Send for MatMulJob {}

struct WorkerState {
    job: Option<MatMulJob>,
    busy: bool,
    shutdown: bool,
}

struct MatMulWorker {
    shared: Arc<(Mutex<WorkerState>, Condvar, Condvar)>,
    handle: Option<JoinHandle<()>>,
}

impl MatMulWorker {
    fn new() -> Self {
        let shared = Arc::new((
            Mutex::new(WorkerState {
                job: None,
                busy: false,
                shutdown: false,
            }),
            Condvar::new(),
            Condvar::new(),
        ));
        let worker_shared = Arc::clone(&shared);
        let handle = std::thread::spawn(move || {
            let (lock, work_cvar, done_cvar) = &*worker_shared;
            loop {
                let job = {
                    let mut guard = lock.lock().expect("matmul worker lock poisoned");
                    while guard.job.is_none() && !guard.shutdown {
                        guard = work_cvar.wait(guard).expect("matmul worker wait poisoned");
                    }
                    if guard.shutdown {
                        return;
                    }
                    guard.job.take().expect("worker woke without job")
                };

                // SAFETY: `MatMulWorker::run_split` waits until `busy == false` before returning.
                unsafe {
                    let linear = &*job.linear;
                    let a_slice = std::slice::from_raw_parts(job.a_s8, job.rows * linear.k_pad);
                    let s_slice = std::slice::from_raw_parts(job.a_row_sums, job.rows);
                    let o_slice = std::slice::from_raw_parts_mut(job.out, job.rows * linear.out_dim);
                    linear.compute_rows(a_slice, s_slice, job.a_scale, job.a_zp_s, o_slice);
                }

                let mut guard = lock.lock().expect("matmul worker lock poisoned");
                guard.busy = false;
                done_cvar.notify_one();
            }
        });
        Self {
            shared,
            handle: Some(handle),
        }
    }

    #[allow(clippy::too_many_arguments)]
    fn run_split(
        &self,
        linear: &QuantLinear,
        a_s8: &[i8],
        a_row_sums: &[i32],
        a_scale: f32,
        a_zp_s: i32,
        seq_len: usize,
        out: &mut [f32],
    ) {
        let mid_m = seq_len / 2;
        let n_len = linear.out_dim;
        let (a0, a1) = a_s8.split_at(mid_m * linear.k_pad);
        let (s0, s1) = a_row_sums.split_at(mid_m);
        let (o0, o1) = out.split_at_mut(mid_m * n_len);

        let (lock, work_cvar, done_cvar) = &*self.shared;
        {
            let mut guard = lock.lock().expect("matmul worker lock poisoned");
            guard.job = Some(MatMulJob {
                linear: linear as *const QuantLinear,
                a_s8: a0.as_ptr(),
                a_row_sums: s0.as_ptr(),
                a_scale,
                a_zp_s,
                rows: mid_m,
                out: o0.as_mut_ptr(),
            });
            guard.busy = true;
            work_cvar.notify_one();
        }

        linear.compute_rows(a1, s1, a_scale, a_zp_s, o1);

        let mut guard = lock.lock().expect("matmul worker lock poisoned");
        while guard.busy {
            guard = done_cvar.wait(guard).expect("matmul worker done wait poisoned");
        }
    }
}

impl Drop for MatMulWorker {
    fn drop(&mut self) {
        let (lock, work_cvar, _) = &*self.shared;
        if let Ok(mut guard) = lock.lock() {
            guard.shutdown = true;
            work_cvar.notify_one();
        }
        if let Some(handle) = self.handle.take() {
            let _ = handle.join();
        }
    }
}

impl QuantLinear {
    fn take(
        map: &mut HashMap<String, RawOnnxTensor>,
        matmul_prefix: &str,
        bias_name: &str,
    ) -> Result<Self, String> {
        let w = map
            .remove(&format!("{matmul_prefix}_quantized"))
            .ok_or_else(|| format!("Missing {matmul_prefix}_quantized"))?;
        let scale = map
            .remove(&format!("{matmul_prefix}_scale"))
            .ok_or_else(|| format!("Missing {matmul_prefix}_scale"))?
            .as_f32_vec()?;
        let zp = map
            .remove(&format!("{matmul_prefix}_zero_point"))
            .ok_or_else(|| format!("Missing {matmul_prefix}_zero_point"))?
            .as_i8_vec()?;
        let bias = map
            .remove(bias_name)
            .ok_or_else(|| format!("Missing {bias_name}"))?
            .as_f32_vec()?;

        if w.dims.len() != 2 {
            return Err(format!("Expected 2D quantized weight for {matmul_prefix}"));
        }
        let in_dim = w.dims[0];
        let out_dim = w.dims[1];
        if scale.len() != out_dim || zp.len() != out_dim || bias.len() != out_dim {
            return Err(format!("Dimension mismatch at {matmul_prefix}"));
        }
        let k_pad = (in_dim + 15) & !15;
        let w_raw = w.as_i8_vec()?;
        let mut w_t = vec![0i8; out_dim * k_pad];
        let mut w_sum = vec![0i32; out_dim];
        for k in 0..in_dim {
            let row_off = k * out_dim;
            for n in 0..out_dim {
                let val = w_raw[row_off + n];
                w_t[n * k_pad + k] = val;
                w_sum[n] += val as i32;
            }
        }
        let w_zp = zp.into_iter().map(|z| z as i32).collect();
        Ok(Self {
            w_t,
            w_sum,
            w_zp,
            w_scale: scale,
            bias,
            in_dim,
            k_pad,
            out_dim,
        })
    }

    #[allow(clippy::too_many_arguments)]
    fn forward_quantized(
        &self,
        worker: &MatMulWorker,
        a_s8: &[i8],
        a_row_sums: &[i32],
        a_scale: f32,
        a_zp_s: i32,
        seq_len: usize,
        out: &mut Vec<f32>,
    ) {
        let n_len = self.out_dim;
        out.resize(seq_len * n_len, 0.0);

        if seq_len > 12 && n_len >= 256 {
            worker.run_split(
                self,
                a_s8,
                a_row_sums,
                a_scale,
                a_zp_s,
                seq_len,
                &mut out[..seq_len * n_len],
            );
        } else {
            self.compute_rows(a_s8, a_row_sums, a_scale, a_zp_s, &mut out[..seq_len * n_len]);
        }
    }

    #[inline]
    fn compute_rows(
        &self,
        a_s8: &[i8],
        a_row_sums: &[i32],
        a_scale: f32,
        a_zp_s: i32,
        out: &mut [f32],
    ) {
        #[cfg(target_arch = "aarch64")]
        {
            if std::arch::is_aarch64_feature_detected!("dotprod") {
                // SAFETY: runtime-detected `dotprod` feature before calling target_feature fn.
                unsafe {
                    self.compute_rows_dotprod(a_s8, a_row_sums, a_scale, a_zp_s, out);
                }
                return;
            }
            // SAFETY: baseline ARMv8.0 NEON is mandatory on all aarch64 targets.
            unsafe {
                self.compute_rows_neon(a_s8, a_row_sums, a_scale, a_zp_s, out);
            }
        }
        #[cfg(not(target_arch = "aarch64"))]
        self.compute_rows_scalar(a_s8, a_row_sums, a_scale, a_zp_s, out);
    }

    #[cfg(target_arch = "aarch64")]
    #[target_feature(enable = "dotprod")]
    unsafe fn compute_rows_dotprod(
        &self,
        a_s8: &[i8],
        a_row_sums: &[i32],
        a_scale: f32,
        a_zp_s: i32,
        out: &mut [f32],
    ) {
        use std::arch::aarch64::{vaddvq_s32, vdotq_s32, vdupq_n_s32, vld1q_s8};
        let k_len = self.in_dim as i32;
        let k_pad = self.k_pad;
        let n_len = self.out_dim;
        let m_len = a_row_sums.len();
        let mut m = 0usize;

        // 4x4 register-tiled loop: reuses each weight vector across 4 input tokens.
        while m + 4 <= m_len {
            let a0 = &a_s8[m * k_pad..(m + 1) * k_pad];
            let a1 = &a_s8[(m + 1) * k_pad..(m + 2) * k_pad];
            let a2 = &a_s8[(m + 2) * k_pad..(m + 3) * k_pad];
            let a3 = &a_s8[(m + 3) * k_pad..(m + 4) * k_pad];
            let asums = [
                a_row_sums[m],
                a_row_sums[m + 1],
                a_row_sums[m + 2],
                a_row_sums[m + 3],
            ];
            let mut n = 0usize;

            while n + 4 <= n_len {
                let w0 = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let w1 = &self.w_t[(n + 1) * k_pad..(n + 2) * k_pad];
                let w2 = &self.w_t[(n + 2) * k_pad..(n + 3) * k_pad];
                let w3 = &self.w_t[(n + 3) * k_pad..(n + 4) * k_pad];

                let dots = unsafe {
                    let mut c00 = vdupq_n_s32(0);
                    let mut c01 = vdupq_n_s32(0);
                    let mut c02 = vdupq_n_s32(0);
                    let mut c03 = vdupq_n_s32(0);
                    let mut c10 = vdupq_n_s32(0);
                    let mut c11 = vdupq_n_s32(0);
                    let mut c12 = vdupq_n_s32(0);
                    let mut c13 = vdupq_n_s32(0);
                    let mut c20 = vdupq_n_s32(0);
                    let mut c21 = vdupq_n_s32(0);
                    let mut c22 = vdupq_n_s32(0);
                    let mut c23 = vdupq_n_s32(0);
                    let mut c30 = vdupq_n_s32(0);
                    let mut c31 = vdupq_n_s32(0);
                    let mut c32 = vdupq_n_s32(0);
                    let mut c33 = vdupq_n_s32(0);

                    let mut k = 0usize;
                    while k < k_pad {
                        let va0 = vld1q_s8(a0.as_ptr().add(k));
                        let va1 = vld1q_s8(a1.as_ptr().add(k));
                        let va2 = vld1q_s8(a2.as_ptr().add(k));
                        let va3 = vld1q_s8(a3.as_ptr().add(k));
                        let vw0 = vld1q_s8(w0.as_ptr().add(k));
                        let vw1 = vld1q_s8(w1.as_ptr().add(k));
                        let vw2 = vld1q_s8(w2.as_ptr().add(k));
                        let vw3 = vld1q_s8(w3.as_ptr().add(k));

                        c00 = vdotq_s32(c00, va0, vw0);
                        c01 = vdotq_s32(c01, va0, vw1);
                        c02 = vdotq_s32(c02, va0, vw2);
                        c03 = vdotq_s32(c03, va0, vw3);

                        c10 = vdotq_s32(c10, va1, vw0);
                        c11 = vdotq_s32(c11, va1, vw1);
                        c12 = vdotq_s32(c12, va1, vw2);
                        c13 = vdotq_s32(c13, va1, vw3);

                        c20 = vdotq_s32(c20, va2, vw0);
                        c21 = vdotq_s32(c21, va2, vw1);
                        c22 = vdotq_s32(c22, va2, vw2);
                        c23 = vdotq_s32(c23, va2, vw3);

                        c30 = vdotq_s32(c30, va3, vw0);
                        c31 = vdotq_s32(c31, va3, vw1);
                        c32 = vdotq_s32(c32, va3, vw2);
                        c33 = vdotq_s32(c33, va3, vw3);

                        k += 16;
                    }

                    [
                        [vaddvq_s32(c00), vaddvq_s32(c01), vaddvq_s32(c02), vaddvq_s32(c03)],
                        [vaddvq_s32(c10), vaddvq_s32(c11), vaddvq_s32(c12), vaddvq_s32(c13)],
                        [vaddvq_s32(c20), vaddvq_s32(c21), vaddvq_s32(c22), vaddvq_s32(c23)],
                        [vaddvq_s32(c30), vaddvq_s32(c31), vaddvq_s32(c32), vaddvq_s32(c33)],
                    ]
                };

                #[allow(clippy::needless_range_loop)]
                for j in 0..4 {
                    let nj = n + j;
                    let zp_b = self.w_zp[nj];
                    let col_scale = a_scale * self.w_scale[nj];
                    let col_bias = self.bias[nj];
                    let col_const = a_zp_s * (k_len * zp_b - self.w_sum[nj]);
                    for (t, &a_sum) in asums.iter().enumerate() {
                        let int_val = dots[t][j] - zp_b * a_sum + col_const;
                        out[(m + t) * n_len + nj] = (int_val as f32) * col_scale + col_bias;
                    }
                }
                n += 4;
            }

            while n < n_len {
                let wn = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let dots = unsafe {
                    let mut c0 = vdupq_n_s32(0);
                    let mut c1 = vdupq_n_s32(0);
                    let mut c2 = vdupq_n_s32(0);
                    let mut c3 = vdupq_n_s32(0);
                    let mut k = 0usize;
                    while k < k_pad {
                        let vw = vld1q_s8(wn.as_ptr().add(k));
                        c0 = vdotq_s32(c0, vld1q_s8(a0.as_ptr().add(k)), vw);
                        c1 = vdotq_s32(c1, vld1q_s8(a1.as_ptr().add(k)), vw);
                        c2 = vdotq_s32(c2, vld1q_s8(a2.as_ptr().add(k)), vw);
                        c3 = vdotq_s32(c3, vld1q_s8(a3.as_ptr().add(k)), vw);
                        k += 16;
                    }
                    [vaddvq_s32(c0), vaddvq_s32(c1), vaddvq_s32(c2), vaddvq_s32(c3)]
                };
                let zp_b = self.w_zp[n];
                let col_scale = a_scale * self.w_scale[n];
                let col_bias = self.bias[n];
                let col_const = a_zp_s * (k_len * zp_b - self.w_sum[n]);
                for (t, &a_sum) in asums.iter().enumerate() {
                    let int_val = dots[t] - zp_b * a_sum + col_const;
                    out[(m + t) * n_len + n] = (int_val as f32) * col_scale + col_bias;
                }
                n += 1;
            }
            m += 4;
        }

        while m < m_len {
            let a_row = &a_s8[m * k_pad..(m + 1) * k_pad];
            let a_sum = a_row_sums[m];
            let out_row = &mut out[m * n_len..(m + 1) * n_len];
            let mut n = 0usize;

            while n + 4 <= n_len {
                let w0 = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let w1 = &self.w_t[(n + 1) * k_pad..(n + 2) * k_pad];
                let w2 = &self.w_t[(n + 2) * k_pad..(n + 3) * k_pad];
                let w3 = &self.w_t[(n + 3) * k_pad..(n + 4) * k_pad];

                let dots = unsafe {
                    let mut acc0 = vdupq_n_s32(0);
                    let mut acc1 = vdupq_n_s32(0);
                    let mut acc2 = vdupq_n_s32(0);
                    let mut acc3 = vdupq_n_s32(0);

                    let mut k = 0usize;
                    while k < k_pad {
                        let va = vld1q_s8(a_row.as_ptr().add(k));
                        acc0 = vdotq_s32(acc0, va, vld1q_s8(w0.as_ptr().add(k)));
                        acc1 = vdotq_s32(acc1, va, vld1q_s8(w1.as_ptr().add(k)));
                        acc2 = vdotq_s32(acc2, va, vld1q_s8(w2.as_ptr().add(k)));
                        acc3 = vdotq_s32(acc3, va, vld1q_s8(w3.as_ptr().add(k)));
                        k += 16;
                    }

                    [
                        vaddvq_s32(acc0),
                        vaddvq_s32(acc1),
                        vaddvq_s32(acc2),
                        vaddvq_s32(acc3),
                    ]
                };
                for (j, &dot) in dots.iter().enumerate() {
                    let nj = n + j;
                    let zp_b = self.w_zp[nj];
                    let int_val =
                        dot - zp_b * a_sum + a_zp_s * (k_len * zp_b - self.w_sum[nj]);
                    out_row[nj] = (int_val as f32) * (a_scale * self.w_scale[nj]) + self.bias[nj];
                }
                n += 4;
            }

            while n < n_len {
                let wn = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let dot = unsafe {
                    let mut acc = vdupq_n_s32(0);
                    let mut k = 0usize;
                    while k < k_pad {
                        let va = vld1q_s8(a_row.as_ptr().add(k));
                        let vw = vld1q_s8(wn.as_ptr().add(k));
                        acc = vdotq_s32(acc, va, vw);
                        k += 16;
                    }
                    vaddvq_s32(acc)
                };
                let zp_b = self.w_zp[n];
                let int_val = dot - zp_b * a_sum + a_zp_s * (k_len * zp_b - self.w_sum[n]);
                out_row[n] = (int_val as f32) * (a_scale * self.w_scale[n]) + self.bias[n];
                n += 1;
            }
            m += 1;
        }
    }

    #[cfg(target_arch = "aarch64")]
    #[target_feature(enable = "neon")]
    unsafe fn compute_rows_neon(
        &self,
        a_s8: &[i8],
        a_row_sums: &[i32],
        a_scale: f32,
        a_zp_s: i32,
        out: &mut [f32],
    ) {
        use std::arch::aarch64::{
            vaddq_s16, vaddvq_s32, vdupq_n_s32, vget_low_s8, vld1q_s8, vmull_high_s8, vmull_s8,
            vpadalq_s16,
        };
        let k_len = self.in_dim as i32;
        let k_pad = self.k_pad;
        let n_len = self.out_dim;
        let m_len = a_row_sums.len();
        let mut m = 0usize;

        // 2x4 baseline ARMv8.0 NEON tiling (fits cleanly in 16 vector registers).
        while m + 2 <= m_len {
            let a0 = &a_s8[m * k_pad..(m + 1) * k_pad];
            let a1 = &a_s8[(m + 1) * k_pad..(m + 2) * k_pad];
            let asum0 = a_row_sums[m];
            let asum1 = a_row_sums[m + 1];
            let mut n = 0usize;

            while n + 4 <= n_len {
                let w0 = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let w1 = &self.w_t[(n + 1) * k_pad..(n + 2) * k_pad];
                let w2 = &self.w_t[(n + 2) * k_pad..(n + 3) * k_pad];
                let w3 = &self.w_t[(n + 3) * k_pad..(n + 4) * k_pad];

                let dots = unsafe {
                    let mut c00 = vdupq_n_s32(0);
                    let mut c01 = vdupq_n_s32(0);
                    let mut c02 = vdupq_n_s32(0);
                    let mut c03 = vdupq_n_s32(0);
                    let mut c10 = vdupq_n_s32(0);
                    let mut c11 = vdupq_n_s32(0);
                    let mut c12 = vdupq_n_s32(0);
                    let mut c13 = vdupq_n_s32(0);

                    let mut k = 0usize;
                    while k < k_pad {
                        let va0 = vld1q_s8(a0.as_ptr().add(k));
                        let va1 = vld1q_s8(a1.as_ptr().add(k));
                        let va0_lo = vget_low_s8(va0);
                        let va1_lo = vget_low_s8(va1);

                        let vw0 = vld1q_s8(w0.as_ptr().add(k));
                        let vw0_lo = vget_low_s8(vw0);
                        c00 = vpadalq_s16(c00, vaddq_s16(vmull_s8(va0_lo, vw0_lo), vmull_high_s8(va0, vw0)));
                        c10 = vpadalq_s16(c10, vaddq_s16(vmull_s8(va1_lo, vw0_lo), vmull_high_s8(va1, vw0)));

                        let vw1 = vld1q_s8(w1.as_ptr().add(k));
                        let vw1_lo = vget_low_s8(vw1);
                        c01 = vpadalq_s16(c01, vaddq_s16(vmull_s8(va0_lo, vw1_lo), vmull_high_s8(va0, vw1)));
                        c11 = vpadalq_s16(c11, vaddq_s16(vmull_s8(va1_lo, vw1_lo), vmull_high_s8(va1, vw1)));

                        let vw2 = vld1q_s8(w2.as_ptr().add(k));
                        let vw2_lo = vget_low_s8(vw2);
                        c02 = vpadalq_s16(c02, vaddq_s16(vmull_s8(va0_lo, vw2_lo), vmull_high_s8(va0, vw2)));
                        c12 = vpadalq_s16(c12, vaddq_s16(vmull_s8(va1_lo, vw2_lo), vmull_high_s8(va1, vw2)));

                        let vw3 = vld1q_s8(w3.as_ptr().add(k));
                        let vw3_lo = vget_low_s8(vw3);
                        c03 = vpadalq_s16(c03, vaddq_s16(vmull_s8(va0_lo, vw3_lo), vmull_high_s8(va0, vw3)));
                        c13 = vpadalq_s16(c13, vaddq_s16(vmull_s8(va1_lo, vw3_lo), vmull_high_s8(va1, vw3)));

                        k += 16;
                    }

                    [
                        [vaddvq_s32(c00), vaddvq_s32(c01), vaddvq_s32(c02), vaddvq_s32(c03)],
                        [vaddvq_s32(c10), vaddvq_s32(c11), vaddvq_s32(c12), vaddvq_s32(c13)],
                    ]
                };

                #[allow(clippy::needless_range_loop)]
                for j in 0..4 {
                    let nj = n + j;
                    let zp_b = self.w_zp[nj];
                    let col_scale = a_scale * self.w_scale[nj];
                    let col_bias = self.bias[nj];
                    let col_const = a_zp_s * (k_len * zp_b - self.w_sum[nj]);
                    out[m * n_len + nj] = ((dots[0][j] - zp_b * asum0 + col_const) as f32) * col_scale + col_bias;
                    out[(m + 1) * n_len + nj] = ((dots[1][j] - zp_b * asum1 + col_const) as f32) * col_scale + col_bias;
                }
                n += 4;
            }

            while n < n_len {
                let wn = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let dots = unsafe {
                    let mut c0 = vdupq_n_s32(0);
                    let mut c1 = vdupq_n_s32(0);
                    let mut k = 0usize;
                    while k < k_pad {
                        let va0 = vld1q_s8(a0.as_ptr().add(k));
                        let va1 = vld1q_s8(a1.as_ptr().add(k));
                        let vw = vld1q_s8(wn.as_ptr().add(k));
                        let vw_lo = vget_low_s8(vw);
                        c0 = vpadalq_s16(c0, vaddq_s16(vmull_s8(vget_low_s8(va0), vw_lo), vmull_high_s8(va0, vw)));
                        c1 = vpadalq_s16(c1, vaddq_s16(vmull_s8(vget_low_s8(va1), vw_lo), vmull_high_s8(va1, vw)));
                        k += 16;
                    }
                    [vaddvq_s32(c0), vaddvq_s32(c1)]
                };
                let zp_b = self.w_zp[n];
                let col_scale = a_scale * self.w_scale[n];
                let col_bias = self.bias[n];
                let col_const = a_zp_s * (k_len * zp_b - self.w_sum[n]);
                out[m * n_len + n] = ((dots[0] - zp_b * asum0 + col_const) as f32) * col_scale + col_bias;
                out[(m + 1) * n_len + n] = ((dots[1] - zp_b * asum1 + col_const) as f32) * col_scale + col_bias;
                n += 1;
            }
            m += 2;
        }

        while m < m_len {
            let a_row = &a_s8[m * k_pad..(m + 1) * k_pad];
            let a_sum = a_row_sums[m];
            let out_row = &mut out[m * n_len..(m + 1) * n_len];
            let mut n = 0usize;

            while n + 4 <= n_len {
                let w0 = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let w1 = &self.w_t[(n + 1) * k_pad..(n + 2) * k_pad];
                let w2 = &self.w_t[(n + 2) * k_pad..(n + 3) * k_pad];
                let w3 = &self.w_t[(n + 3) * k_pad..(n + 4) * k_pad];

                let dots = unsafe {
                    let mut acc0 = vdupq_n_s32(0);
                    let mut acc1 = vdupq_n_s32(0);
                    let mut acc2 = vdupq_n_s32(0);
                    let mut acc3 = vdupq_n_s32(0);

                    let mut k = 0usize;
                    while k < k_pad {
                        let va = vld1q_s8(a_row.as_ptr().add(k));
                        let va_lo = vget_low_s8(va);

                        let vw0 = vld1q_s8(w0.as_ptr().add(k));
                        acc0 = vpadalq_s16(acc0, vaddq_s16(vmull_s8(va_lo, vget_low_s8(vw0)), vmull_high_s8(va, vw0)));

                        let vw1 = vld1q_s8(w1.as_ptr().add(k));
                        acc1 = vpadalq_s16(acc1, vaddq_s16(vmull_s8(va_lo, vget_low_s8(vw1)), vmull_high_s8(va, vw1)));

                        let vw2 = vld1q_s8(w2.as_ptr().add(k));
                        acc2 = vpadalq_s16(acc2, vaddq_s16(vmull_s8(va_lo, vget_low_s8(vw2)), vmull_high_s8(va, vw2)));

                        let vw3 = vld1q_s8(w3.as_ptr().add(k));
                        acc3 = vpadalq_s16(acc3, vaddq_s16(vmull_s8(va_lo, vget_low_s8(vw3)), vmull_high_s8(va, vw3)));

                        k += 16;
                    }

                    [
                        vaddvq_s32(acc0),
                        vaddvq_s32(acc1),
                        vaddvq_s32(acc2),
                        vaddvq_s32(acc3),
                    ]
                };
                for (j, &dot) in dots.iter().enumerate() {
                    let nj = n + j;
                    let zp_b = self.w_zp[nj];
                    let int_val =
                        dot - zp_b * a_sum + a_zp_s * (k_len * zp_b - self.w_sum[nj]);
                    out_row[nj] = (int_val as f32) * (a_scale * self.w_scale[nj]) + self.bias[nj];
                }
                n += 4;
            }

            while n < n_len {
                let wn = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let dot = unsafe {
                    let mut acc = vdupq_n_s32(0);
                    let mut k = 0usize;
                    while k < k_pad {
                        let va = vld1q_s8(a_row.as_ptr().add(k));
                        let vw = vld1q_s8(wn.as_ptr().add(k));
                        let p = vaddq_s16(
                            vmull_s8(vget_low_s8(va), vget_low_s8(vw)),
                            vmull_high_s8(va, vw),
                        );
                        acc = vpadalq_s16(acc, p);
                        k += 16;
                    }
                    vaddvq_s32(acc)
                };
                let zp_b = self.w_zp[n];
                let int_val = dot - zp_b * a_sum + a_zp_s * (k_len * zp_b - self.w_sum[n]);
                out_row[n] = (int_val as f32) * (a_scale * self.w_scale[n]) + self.bias[n];
                n += 1;
            }
            m += 1;
        }
    }

    #[cfg(not(target_arch = "aarch64"))]
    fn compute_rows_scalar(
        &self,
        a_s8: &[i8],
        a_row_sums: &[i32],
        a_scale: f32,
        a_zp_s: i32,
        out: &mut [f32],
    ) {
        let k_len = self.in_dim as i32;
        let k_pad = self.k_pad;
        let n_len = self.out_dim;

        for (m, &a_sum) in a_row_sums.iter().enumerate() {
            let a_row = &a_s8[m * k_pad..(m + 1) * k_pad];
            let out_row = &mut out[m * n_len..(m + 1) * n_len];
            for n in 0..n_len {
                let w_row = &self.w_t[n * k_pad..(n + 1) * k_pad];
                let mut acc = 0i32;
                for (&ak, &wk) in a_row.iter().zip(w_row.iter()) {
                    acc += (ak as i32) * (wk as i32);
                }
                let zp_b = self.w_zp[n];
                let int_val = acc - zp_b * a_sum + a_zp_s * (k_len * zp_b - self.w_sum[n]);
                out_row[n] = (int_val as f32) * (a_scale * self.w_scale[n]) + self.bias[n];
            }
        }
    }
}

#[inline]
fn dynamic_quantize_linear(
    x: &[f32],
    seq_len: usize,
    dim: usize,
    out_s8: &mut Vec<i8>,
    out_row_sums: &mut Vec<i32>,
) -> (f32, i32) {
    let k_pad = (dim + 15) & !15;
    let total = seq_len * dim;
    out_s8.resize(seq_len * k_pad, 0);
    out_row_sums.resize(seq_len, 0);

    let mut x_min = 0.0f32;
    let mut x_max = 0.0f32;
    for &v in &x[..total] {
        if v < x_min {
            x_min = v;
        }
        if v > x_max {
            x_max = v;
        }
    }
    let scale = if x_max == x_min {
        1.0
    } else {
        (x_max - x_min) / 255.0
    };
    let zp_f = (-x_min / scale).round_ties_even().clamp(0.0, 255.0);
    let zp_s = (zp_f as i32) - 128;
    let inv_scale = 1.0 / scale;

    for m in 0..seq_len {
        let src = &x[m * dim..(m + 1) * dim];
        let dst = &mut out_s8[m * k_pad..(m + 1) * k_pad];
        let mut rsum = 0i32;
        for (d, &v) in dst[..dim].iter_mut().zip(src.iter()) {
            let q = (v * inv_scale).round_ties_even() + zp_f;
            let qb = q.clamp(0.0, 255.0) as u8;
            let qs = (qb ^ 0x80) as i8;
            *d = qs;
            rsum += qs as i32;
        }
        if k_pad > dim {
            dst[dim..k_pad].fill(0);
        }
        out_row_sums[m] = rsum;
    }

    (scale, zp_s)
}

#[inline]
fn erf_f32(x: f32) -> f32 {
    let sign = if x < 0.0 { -1.0 } else { 1.0 };
    let ax = x.abs();
    let t = 1.0 / (1.0 + 0.3275911 * ax);
    let poly = ((((1.061_405_4 * t - 1.453_152_1) * t + 1.421_413_8) * t - 0.284_496_72) * t
        + 0.254_829_6)
        * t;
    let y = 1.0 - poly * (-ax * ax).exp();
    sign * y
}

#[inline]
fn gelu_in_place(x: &mut [f32]) {
    let inv_sqrt2 = std::f32::consts::FRAC_1_SQRT_2;
    for v in x.iter_mut() {
        let vx = *v;
        *v = 0.5 * vx * (1.0 + erf_f32(vx * inv_sqrt2));
    }
}

#[inline]
#[allow(clippy::too_many_arguments)]
fn multi_head_self_attention(
    q: &[f32],
    k: &[f32],
    v: &[f32],
    seq_len: usize,
    dim: usize,
    num_heads: usize,
    head_dim: usize,
    score_scale: f32,
    scores_buf: &mut Vec<f32>,
    out_buf: &mut Vec<f32>,
) {
    scores_buf.resize(seq_len, 0.0);
    out_buf.resize(seq_len * dim, 0.0);

    for h in 0..num_heads {
        let h_off = h * head_dim;
        for i in 0..seq_len {
            let qi = &q[i * dim + h_off..i * dim + h_off + head_dim];
            let mut max_s = f32::NEG_INFINITY;
            for j in 0..seq_len {
                let kj = &k[j * dim + h_off..j * dim + h_off + head_dim];
                let mut dot = 0.0f32;
                for (&qa, &ka) in qi.iter().zip(kj.iter()) {
                    dot += qa * ka;
                }
                let scaled = dot * score_scale;
                if scaled > max_s {
                    max_s = scaled;
                }
                scores_buf[j] = scaled;
            }
            let mut exp_sum = 0.0f32;
            for s in scores_buf[..seq_len].iter_mut() {
                let e = (*s - max_s).exp();
                *s = e;
                exp_sum += e;
            }
            let inv_sum = 1.0 / exp_sum;
            let out_slice = &mut out_buf[i * dim + h_off..i * dim + h_off + head_dim];
            out_slice.fill(0.0);
            for j in 0..seq_len {
                let w = scores_buf[j] * inv_sum;
                let vj = &v[j * dim + h_off..j * dim + h_off + head_dim];
                for (o, &vv) in out_slice.iter_mut().zip(vj.iter()) {
                    *o += w * vv;
                }
            }
        }
    }
}

struct BertLayerWeights {
    q: QuantLinear,
    k: QuantLinear,
    v: QuantLinear,
    o: QuantLinear,
    ln1: LayerNormWeights,
    ffn_in: QuantLinear,
    ffn_out: QuantLinear,
    ln2: LayerNormWeights,
}

impl BertLayerWeights {
    fn take(
        map: &mut HashMap<String, RawOnnxTensor>,
        layer_idx: usize,
        mm_base: usize,
    ) -> Result<Self, String> {
        let lp = format!("bert_model.encoder.layer.{layer_idx}");
        Ok(Self {
            q: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{mm_base}"),
                &format!("{lp}.attention.self.query.bias"),
            )?,
            k: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 1),
                &format!("{lp}.attention.self.key.bias"),
            )?,
            v: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 4),
                &format!("{lp}.attention.self.value.bias"),
            )?,
            o: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 10),
                &format!("{lp}.attention.output.dense.bias"),
            )?,
            ln1: LayerNormWeights::take(
                map,
                &format!("{lp}.attention.output.LayerNorm.mod"),
                BERT_LN_EPS,
            )?,
            ffn_in: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 11),
                &format!("{lp}.intermediate.dense.bias"),
            )?,
            ffn_out: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 12),
                &format!("{lp}.output.dense.bias"),
            )?,
            ln2: LayerNormWeights::take(map, &format!("{lp}.output.LayerNorm.mod"), BERT_LN_EPS)?,
        })
    }
}

struct DecoderLayerWeights {
    ln1: LayerNormWeights,
    q: QuantLinear,
    k: QuantLinear,
    v: QuantLinear,
    o: QuantLinear,
    ln2: LayerNormWeights,
    ffn_in: QuantLinear,
    ffn_out: QuantLinear,
}

impl DecoderLayerWeights {
    fn take(
        map: &mut HashMap<String, RawOnnxTensor>,
        layer_idx: usize,
        mm_base: usize,
    ) -> Result<Self, String> {
        let lp = format!("_decoder._cap_seg_encoder.layers.{layer_idx}");
        Ok(Self {
            ln1: LayerNormWeights::take(map, &format!("{lp}.layer_norm_1.mod"), DEC_LN_EPS)?,
            q: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{mm_base}"),
                &format!("{lp}.first_sub_layer.query_net.bias"),
            )?,
            k: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 1),
                &format!("{lp}.first_sub_layer.key_net.bias"),
            )?,
            v: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 2),
                &format!("{lp}.first_sub_layer.value_net.bias"),
            )?,
            o: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 10),
                &format!("{lp}.first_sub_layer.out_projection.bias"),
            )?,
            ln2: LayerNormWeights::take(map, &format!("{lp}.layer_norm_2.mod"), DEC_LN_EPS)?,
            ffn_in: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 11),
                &format!("{lp}.second_sub_layer.dense_in.bias"),
            )?,
            ffn_out: QuantLinear::take(
                map,
                &format!("onnx::MatMul_{}", mm_base + 12),
                &format!("{lp}.second_sub_layer.dense_out.bias"),
            )?,
        })
    }
}

struct PunctWorkspace {
    hidden: Vec<f32>,
    q: Vec<f32>,
    k: Vec<f32>,
    v: Vec<f32>,
    attn_out: Vec<f32>,
    proj: Vec<f32>,
    ffn: Vec<f32>,
    scores: Vec<f32>,
    dec_in: Vec<f32>,
    cap_in: Vec<f32>,
    q_u8: Vec<i8>,
    q_sums: Vec<i32>,
}

impl PunctWorkspace {
    fn new() -> Self {
        Self {
            hidden: Vec::with_capacity(MAX_SEQ_LEN * BERT_DIM),
            q: Vec::with_capacity(MAX_SEQ_LEN * DEC_DIM),
            k: Vec::with_capacity(MAX_SEQ_LEN * DEC_DIM),
            v: Vec::with_capacity(MAX_SEQ_LEN * DEC_DIM),
            attn_out: Vec::with_capacity(MAX_SEQ_LEN * DEC_DIM),
            proj: Vec::with_capacity(MAX_SEQ_LEN * DEC_DIM),
            ffn: Vec::with_capacity(MAX_SEQ_LEN * BERT_FFN),
            scores: Vec::with_capacity(MAX_SEQ_LEN),
            dec_in: Vec::with_capacity(MAX_SEQ_LEN * DEC_DIM),
            cap_in: Vec::with_capacity(MAX_SEQ_LEN * ((DEC_DIM + 1 + 15) & !15)),
            q_u8: Vec::with_capacity(MAX_SEQ_LEN * BERT_FFN),
            q_sums: Vec::with_capacity(MAX_SEQ_LEN),
        }
    }
}

struct PunctRuntime {
    ws: PunctWorkspace,
    worker: MatMulWorker,
}

/// Pure-Rust zero-dependency INT8 Transformer auto-punctuation engine.
/// Directly parses `model_int8.onnx` initializers and executes exact
/// DynamicQuantizeLinear + MatMulInteger arithmetic.
pub struct PunctEngine {
    tokenizer: PunctTokenizer,
    word_emb: QuantEmbedding,
    pos_emb: QuantEmbedding,
    tok_emb: QuantEmbedding,
    emb_ln: LayerNormWeights,
    position_ids: Vec<usize>,
    bert_layers: [BertLayerWeights; 6],
    post_head: QuantLinear,
    punct_emb: QuantEmbedding,
    dec_layers: [DecoderLayerWeights; 2],
    seg_head: QuantLinear,
    cap_head_0: QuantLinear,
    cap_head_1: QuantLinear,
    runtime: Mutex<PunctRuntime>,
}

impl PunctEngine {
    pub fn load(model_path: &str, spm_path: &str) -> Result<Self, String> {
        let tokenizer = PunctTokenizer::from_file(spm_path)?;
        let raw_bytes = std::fs::read(Path::new(model_path))
            .map_err(|e| format!("Failed to read punctuation ONNX model: {e}"))?;
        let mut init_map = parse_onnx_initializers(&raw_bytes)?;
        drop(raw_bytes);

        let pos_ids_i64 = init_map
            .remove("bert_model.embeddings.position_ids")
            .ok_or_else(|| "Missing position_ids initializer".to_string())?
            .as_i64_vec()?;
        let position_ids: Vec<usize> = pos_ids_i64.into_iter().map(|v| v as usize).collect();

        let word_emb = QuantEmbedding::take(&mut init_map, "bert_model.embeddings.word_embeddings")?;
        let pos_emb =
            QuantEmbedding::take(&mut init_map, "bert_model.embeddings.position_embeddings")?;
        let tok_emb =
            QuantEmbedding::take(&mut init_map, "bert_model.embeddings.token_type_embeddings")?;
        let emb_ln =
            LayerNormWeights::take(&mut init_map, "bert_model.embeddings.LayerNorm.mod", BERT_LN_EPS)?;

        let bert_bases = [1180usize, 1193, 1206, 1219, 1232, 1245];
        let bert_layers = [
            BertLayerWeights::take(&mut init_map, 0, bert_bases[0])?,
            BertLayerWeights::take(&mut init_map, 1, bert_bases[1])?,
            BertLayerWeights::take(&mut init_map, 2, bert_bases[2])?,
            BertLayerWeights::take(&mut init_map, 3, bert_bases[3])?,
            BertLayerWeights::take(&mut init_map, 4, bert_bases[4])?,
            BertLayerWeights::take(&mut init_map, 5, bert_bases[5])?,
        ];

        let post_head = QuantLinear::take(
            &mut init_map,
            "onnx::MatMul_1258",
            "_decoder._punct_head_post._linears.0.bias",
        )?;
        let punct_emb = QuantEmbedding::take(&mut init_map, "_decoder._punct_emb")?;

        let dec_layers = [
            DecoderLayerWeights::take(&mut init_map, 0, 1259)?,
            DecoderLayerWeights::take(&mut init_map, 1, 1272)?,
        ];

        let seg_head = QuantLinear::take(
            &mut init_map,
            "onnx::MatMul_1286",
            "_decoder._seg_head._linears.0.bias",
        )?;
        let cap_head_0 = QuantLinear::take(
            &mut init_map,
            "onnx::MatMul_1292",
            "_decoder._cap_head._linears.0.bias",
        )?;
        let cap_head_1 = QuantLinear::take(
            &mut init_map,
            "onnx::MatMul_1293",
            "_decoder._cap_head._linears.1.bias",
        )?;

        Ok(Self {
            tokenizer,
            word_emb,
            pos_emb,
            tok_emb,
            emb_ln,
            position_ids,
            bert_layers,
            post_head,
            punct_emb,
            dec_layers,
            seg_head,
            cap_head_0,
            cap_head_1,
            runtime: Mutex::new(PunctRuntime {
                ws: PunctWorkspace::new(),
                worker: MatMulWorker::new(),
            }),
        })
    }

    pub fn is_supported_language(lang: &str) -> bool {
        matches!(lang.trim().to_ascii_lowercase().as_str(), "bn" | "en" | "ar" | "hi")
    }

    /// Runs full INT8 Transformer inference for `[bos, ...tokens..., eos]`, returning `(post_preds, cap_preds_flat_16)`.
    #[cfg(test)]
    pub fn run_raw_ids(&self, seq_ids: &[i64]) -> Result<(Vec<i64>, Vec<bool>), String> {
        self.run_raw_ids_with_caps(seq_ids, true)
    }

    /// Runs INT8 Transformer inference, optionally skipping `_cap_seg_encoder` and capitalization heads
    /// when `need_caps == false` (e.g. Bangla / Arabic / Hindi).
    pub fn run_raw_ids_with_caps(
        &self,
        seq_ids: &[i64],
        need_caps: bool,
    ) -> Result<(Vec<i64>, Vec<bool>), String> {
        let seq_len = seq_ids.len();
        if seq_len == 0 {
            return Ok((Vec::new(), Vec::new()));
        }
        if seq_len > self.position_ids.len() {
            return Err(format!(
                "Sequence length {seq_len} exceeds position_ids {}",
                self.position_ids.len()
            ));
        }

        let mut rt_guard = self
            .runtime
            .lock()
            .map_err(|_| "PunctEngine runtime lock poisoned".to_string())?;
        let rt = &mut *rt_guard;
        let ws = &mut rt.ws;
        let worker = &rt.worker;
        ws.hidden.resize(seq_len * BERT_DIM, 0.0);

        for (t, &tok_id) in seq_ids.iter().enumerate() {
            let dst = &mut ws.hidden[t * BERT_DIM..(t + 1) * BERT_DIM];
            self.word_emb.write_row(tok_id.max(0) as usize, dst);
            self.tok_emb.accumulate_row(0, dst);
            self.pos_emb.accumulate_row(self.position_ids[t], dst);
        }
        self.emb_ln.forward_in_place(&mut ws.hidden, seq_len);

        let bert_attn_scale = 1.0 / (BERT_HEAD_DIM as f32).sqrt();
        for layer in &self.bert_layers {
            let (xs, xzp) = dynamic_quantize_linear(
                &ws.hidden,
                seq_len,
                BERT_DIM,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .q
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, xs, xzp, seq_len, &mut ws.q);
            layer
                .k
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, xs, xzp, seq_len, &mut ws.k);
            layer
                .v
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, xs, xzp, seq_len, &mut ws.v);

            multi_head_self_attention(
                &ws.q,
                &ws.k,
                &ws.v,
                seq_len,
                BERT_DIM,
                BERT_HEADS,
                BERT_HEAD_DIM,
                bert_attn_scale,
                &mut ws.scores,
                &mut ws.attn_out,
            );

            let (os, ozp) = dynamic_quantize_linear(
                &ws.attn_out,
                seq_len,
                BERT_DIM,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .o
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, os, ozp, seq_len, &mut ws.proj);
            for (h, &p) in ws.hidden.iter_mut().zip(ws.proj.iter()) {
                *h += p;
            }
            layer.ln1.forward_in_place(&mut ws.hidden, seq_len);

            let (fs, fzp) = dynamic_quantize_linear(
                &ws.hidden,
                seq_len,
                BERT_DIM,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .ffn_in
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, fs, fzp, seq_len, &mut ws.ffn);
            gelu_in_place(&mut ws.ffn[..seq_len * BERT_FFN]);

            let (fos, fozp) = dynamic_quantize_linear(
                &ws.ffn,
                seq_len,
                BERT_FFN,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .ffn_out
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, fos, fozp, seq_len, &mut ws.proj);
            for (h, &p) in ws.hidden.iter_mut().zip(ws.proj.iter()) {
                *h += p;
            }
            layer.ln2.forward_in_place(&mut ws.hidden, seq_len);
        }

        // Post-punctuation head from BERT final hidden states.
        let (bs, bzp) = dynamic_quantize_linear(
            &ws.hidden,
            seq_len,
            BERT_DIM,
            &mut ws.q_u8,
            &mut ws.q_sums,
        );
        self.post_head
            .forward_quantized(worker, &ws.q_u8, &ws.q_sums, bs, bzp, seq_len, &mut ws.proj);

        let mut post_preds = Vec::with_capacity(seq_len);
        for t in 0..seq_len {
            let logits = &ws.proj[t * 16..(t + 1) * 16];
            let mut best_idx = 0usize;
            let mut best_val = f32::NEG_INFINITY;
            for (idx, &v) in logits.iter().enumerate() {
                if v > best_val {
                    best_val = v;
                    best_idx = idx;
                }
            }
            post_preds.push(best_idx as i64);
        }

        if !need_caps {
            return Ok((post_preds, Vec::new()));
        }

        // Concat [bert_out[t], punct_emb[post_preds[t]]] -> dec_in [seq_len, 516]
        ws.dec_in.resize(seq_len * DEC_DIM, 0.0);
        for t in 0..seq_len {
            let src = &ws.hidden[t * BERT_DIM..(t + 1) * BERT_DIM];
            let dst = &mut ws.dec_in[t * DEC_DIM..(t + 1) * DEC_DIM];
            dst[..BERT_DIM].copy_from_slice(src);
            self.punct_emb
                .write_row(post_preds[t] as usize, &mut dst[BERT_DIM..]);
        }

        // 2-layer decoder (`_cap_seg_encoder`)
        let dec_attn_scale = 1.0 / (DEC_HEAD_DIM as f32).sqrt();
        for layer in &self.dec_layers {
            let (xs, xzp) = dynamic_quantize_linear(
                &ws.dec_in,
                seq_len,
                DEC_DIM,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .q
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, xs, xzp, seq_len, &mut ws.q);
            layer
                .k
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, xs, xzp, seq_len, &mut ws.k);
            layer
                .v
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, xs, xzp, seq_len, &mut ws.v);

            multi_head_self_attention(
                &ws.q,
                &ws.k,
                &ws.v,
                seq_len,
                DEC_DIM,
                DEC_HEADS,
                DEC_HEAD_DIM,
                dec_attn_scale,
                &mut ws.scores,
                &mut ws.attn_out,
            );

            let (os, ozp) = dynamic_quantize_linear(
                &ws.attn_out,
                seq_len,
                DEC_DIM,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .o
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, os, ozp, seq_len, &mut ws.proj);
            for (h, &p) in ws.dec_in.iter_mut().zip(ws.proj.iter()) {
                *h += p;
            }
            layer.ln1.forward_in_place(&mut ws.dec_in, seq_len);

            let (fs, fzp) = dynamic_quantize_linear(
                &ws.dec_in,
                seq_len,
                DEC_DIM,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .ffn_in
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, fs, fzp, seq_len, &mut ws.ffn);
            for v in ws.ffn[..seq_len * DEC_FFN].iter_mut() {
                if *v < 0.0 {
                    *v = 0.0;
                }
            }

            let (fos, fozp) = dynamic_quantize_linear(
                &ws.ffn,
                seq_len,
                DEC_FFN,
                &mut ws.q_u8,
                &mut ws.q_sums,
            );
            layer
                .ffn_out
                .forward_quantized(worker, &ws.q_u8, &ws.q_sums, fos, fozp, seq_len, &mut ws.proj);
            for (h, &p) in ws.dec_in.iter_mut().zip(ws.proj.iter()) {
                *h += p;
            }
            layer.ln2.forward_in_place(&mut ws.dec_in, seq_len);
        }

        // Segment head + ScatterND(t=0 -> 1) + Pad([1,0]) + Slice(0..-1)
        let (ds, dzp) = dynamic_quantize_linear(
            &ws.dec_in,
            seq_len,
            DEC_DIM,
            &mut ws.q_u8,
            &mut ws.q_sums,
        );
        self.seg_head
            .forward_quantized(worker, &ws.q_u8, &ws.q_sums, ds, dzp, seq_len, &mut ws.proj);

        let mut seg_argmax = Vec::with_capacity(seq_len);
        for t in 0..seq_len {
            let l0 = ws.proj[t * 2];
            let l1 = ws.proj[t * 2 + 1];
            seg_argmax.push(if l1 > l0 { 1.0f32 } else { 0.0f32 });
        }

        ws.cap_in.resize(seq_len * (DEC_DIM + 1), 0.0);
        for t in 0..seq_len {
            let src = &ws.dec_in[t * DEC_DIM..(t + 1) * DEC_DIM];
            let dst = &mut ws.cap_in[t * (DEC_DIM + 1)..(t + 1) * (DEC_DIM + 1)];
            dst[..DEC_DIM].copy_from_slice(src);
            dst[DEC_DIM] = match t {
                0 => 0.0,
                1 => 1.0,
                _ => seg_argmax[t - 1],
            };
        }

        // Capitalization MLP head: 517 -> ReLU(128) -> 16 -> sigmoid(x) > 0.5
        let (cs0, czp0) = dynamic_quantize_linear(
            &ws.cap_in,
            seq_len,
            DEC_DIM + 1,
            &mut ws.q_u8,
            &mut ws.q_sums,
        );
        self.cap_head_0
            .forward_quantized(worker, &ws.q_u8, &ws.q_sums, cs0, czp0, seq_len, &mut ws.ffn);
        for v in ws.ffn[..seq_len * 128].iter_mut() {
            if *v < 0.0 {
                *v = 0.0;
            }
        }

        let (cs1, czp1) =
            dynamic_quantize_linear(&ws.ffn, seq_len, 128, &mut ws.q_u8, &mut ws.q_sums);
        self.cap_head_1
            .forward_quantized(worker, &ws.q_u8, &ws.q_sums, cs1, czp1, seq_len, &mut ws.proj);

        let cap_preds: Vec<bool> = ws.proj[..seq_len * 16].iter().map(|&v| v > 0.0).collect();
        Ok((post_preds, cap_preds))
    }

    /// Restores punctuation onto exact original words with zero word alteration and
    /// configurable trailing sentence-end control.
    pub fn punctuate(
        &self,
        text: &str,
        lang: &str,
        auto_end_sentence: bool,
        is_final_stop_or_pause: bool,
        starts_at_sentence_boundary: bool,
    ) -> String {
        if !Self::is_supported_language(lang) || text.trim().is_empty() {
            return text.to_string();
        }

        let normalized_input = strip_punctuation_preserving_numbers(text);
        if normalized_input.is_empty() {
            return text.to_string();
        }
        let original_words: Vec<&str> = normalized_input
            .split(' ')
            .filter(|w| !w.is_empty())
            .collect();
        if original_words.is_empty() {
            return text.to_string();
        }

        let joined = original_words.join(" ");
        let encoded = self.tokenizer.encode_with_word_spans(&joined);
        if encoded.ids.is_empty() || encoded.word_spans.len() != original_words.len() {
            return text.to_string();
        }

        let max_body_tokens = MAX_SEQ_LEN - 2;
        let total_tokens = encoded.ids.len();

        let (prefix_text, working_words, final_ids, working_spans) =
            if total_tokens + 2 <= MAX_SEQ_LEN {
                let mut ids_i64 = Vec::with_capacity(total_tokens + 2);
                ids_i64.push(self.tokenizer.bos_id() as i64);
                ids_i64.extend(encoded.ids.iter().map(|&id| id as i64));
                ids_i64.push(self.tokenizer.eos_id() as i64);
                let spans: Vec<(usize, usize)> = encoded
                    .word_spans
                    .iter()
                    .map(|&(s, e)| (s + 1, e + 1))
                    .collect();
                (String::new(), original_words.clone(), ids_i64, spans)
            } else {
                let suffix_start = find_tail_start_word_idx(&encoded.word_spans, max_body_tokens);
                if suffix_start == 0 || suffix_start >= original_words.len() {
                    return text.to_string();
                }
                let sub_words = original_words[suffix_start..].to_vec();
                let sub_joined = sub_words.join(" ");
                let re_encoded = self.tokenizer.encode_with_word_spans(&sub_joined);
                if re_encoded.ids.is_empty()
                    || re_encoded.word_spans.len() != sub_words.len()
                    || re_encoded.ids.len() + 2 > MAX_SEQ_LEN
                {
                    return text.to_string();
                }
                let mut ids_i64 = Vec::with_capacity(re_encoded.ids.len() + 2);
                ids_i64.push(self.tokenizer.bos_id() as i64);
                ids_i64.extend(re_encoded.ids.iter().map(|&id| id as i64));
                ids_i64.push(self.tokenizer.eos_id() as i64);
                let spans: Vec<(usize, usize)> = re_encoded
                    .word_spans
                    .iter()
                    .map(|&(s, e)| (s + 1, e + 1))
                    .collect();
                let mut prefix = original_words[..suffix_start].join(" ");
                prefix.push(' ');
                (prefix, sub_words, ids_i64, spans)
            };

        let need_caps = lang.trim().eq_ignore_ascii_case("en");
        let Ok((post_preds, cap_preds)) = self.run_raw_ids_with_caps(&final_ids, need_caps) else {
            return text.to_string();
        };

        let suffix_restored = apply_punctuation_predictions(
            &working_words,
            &working_spans,
            &post_preds,
            &cap_preds,
            lang,
            auto_end_sentence,
            is_final_stop_or_pause,
            starts_at_sentence_boundary && prefix_text.is_empty(),
        );

        let candidate = format!("{prefix_text}{suffix_restored}");
        let trimmed_candidate = candidate.trim();
        if verify_word_integrity(&normalized_input, trimmed_candidate, lang) {
            trimmed_candidate.to_string()
        } else {
            text.to_string()
        }
    }
}

fn find_tail_start_word_idx(word_spans: &[(usize, usize)], max_body_tokens: usize) -> usize {
    let Some(&(_, total_end)) = word_spans.last() else {
        return 0;
    };
    for (idx, &(start, _)) in word_spans.iter().enumerate() {
        if total_end - start < max_body_tokens {
            return idx;
        }
    }
    word_spans.len().saturating_sub(1)
}

#[allow(clippy::too_many_arguments)]
fn apply_punctuation_predictions(
    original_words: &[&str],
    word_spans: &[(usize, usize)],
    post_preds: &[i64],
    cap_preds: &[bool],
    language: &str,
    allow_trailing_sentence_end: bool,
    is_final_stop_or_pause: bool,
    starts_at_sentence_boundary: bool,
) -> String {
    if original_words.is_empty() || original_words.len() != word_spans.len() {
        return original_words.join(" ");
    }

    let lang = language.trim().to_ascii_lowercase();
    let mut out = String::with_capacity(original_words.iter().map(|w| w.len() + 3).sum());
    let mut prev_was_sentence_end = false;

    for (i, &orig) in original_words.iter().enumerate() {
        if i > 0 {
            out.push(' ');
        }
        let (first_seq_idx, last_seq_idx) = word_spans[i];

        if lang == "en" && orig.chars().all(|c| c.is_ascii_lowercase()) {
            let cap_base = first_seq_idx * 16;
            let model_wants_cap = cap_preds.get(cap_base).copied().unwrap_or(false)
                || cap_preds.get(cap_base + 1).copied().unwrap_or(false);
            let allowed_by_pos = i > 0 || starts_at_sentence_boundary;
            let should_cap =
                orig == "i" || prev_was_sentence_end || (allowed_by_pos && model_wants_cap);
            if should_cap {
                let mut chars = orig.chars();
                if let Some(first) = chars.next() {
                    out.push(first.to_ascii_uppercase());
                    out.push_str(chars.as_str());
                }
            } else {
                out.push_str(orig);
            }
        } else {
            out.push_str(orig);
        }

        let raw_label_id = post_preds.get(last_seq_idx).copied().unwrap_or(0) as usize;
        let raw_label = POST_LABELS.get(raw_label_id).copied().unwrap_or("");
        let raw_mark = normalize_label_for_language(raw_label, &lang);

        let is_trailing_end = matches!(raw_mark, "." | "।" | "۔" | "。");
        let final_mark = if i + 1 == original_words.len()
            && is_trailing_end
            && !(allow_trailing_sentence_end && is_final_stop_or_pause)
        {
            ""
        } else {
            raw_mark
        };

        if !final_mark.is_empty() {
            out.push_str(final_mark);
        }
        prev_was_sentence_end = matches!(final_mark, "." | "।" | "۔" | "!" | "?" | "؟" | "。" | "？" | "፧");
    }
    out
}

fn normalize_label_for_language<'a>(raw_label: &'a str, language: &str) -> &'a str {
    match raw_label {
        "." | "。" => {
            if language == "bn" || language == "hi" {
                "।"
            } else {
                "."
            }
        }
        "।" => {
            if language == "en" {
                "."
            } else {
                "।"
            }
        }
        "," | "،" | "、" => {
            if language == "ar" {
                "،"
            } else {
                ","
            }
        }
        "?" | "؟" | "？" => {
            if language == "ar" {
                "؟"
            } else {
                "?"
            }
        }
        ";" | "؛" => ";",
        _ => "",
    }
}

fn is_punct_char(ch: char) -> bool {
    matches!(
        ch,
        '.' | ',' | ';' | ':' | '!' | '?' | '।' | '॥' | '…' | '-' | '—' | '"' | '\''
            | '“' | '”' | '‘' | '’' | '(' | ')' | '؟' | '،'
    )
}

fn strip_punctuation_preserving_numbers(text: &str) -> String {
    let chars: Vec<char> = text.chars().collect();
    let mut out = String::with_capacity(text.len());
    let mut last_was_space = true;
    for (idx, &ch) in chars.iter().enumerate() {
        let keep_num_sep = matches!(ch, '.' | ',' | ':')
            && idx > 0
            && idx + 1 < chars.len()
            && chars[idx - 1].is_ascii_digit()
            && chars[idx + 1].is_ascii_digit();
        if !keep_num_sep && (is_punct_char(ch) || ch.is_whitespace()) {
            if !last_was_space {
                out.push(' ');
                last_was_space = true;
            }
        } else {
            out.push(ch);
            last_was_space = false;
        }
    }
    out.trim().to_string()
}

fn normalized_words(text: &str) -> Vec<String> {
    let mut out = Vec::new();
    let mut cur = String::new();
    for ch in text.chars() {
        if is_punct_char(ch) || ch.is_whitespace() {
            if !cur.is_empty() {
                out.push(std::mem::take(&mut cur));
            }
        } else {
            cur.push(ch);
        }
    }
    if !cur.is_empty() {
        out.push(cur);
    }
    out
}

fn verify_word_integrity(source_text: &str, punctuated_text: &str, language: &str) -> bool {
    let src = normalized_words(source_text);
    let dst = normalized_words(punctuated_text);
    if src.len() != dst.len() {
        return false;
    }
    let allow_ascii_case = language.trim().eq_ignore_ascii_case("en");
    for (s, d) in src.iter().zip(dst.iter()) {
        if s == d {
            continue;
        }
        if !allow_ascii_case {
            return false;
        }
        let s_has_upper = s.chars().any(|c| c.is_ascii_uppercase());
        if s_has_upper || !s.eq_ignore_ascii_case(d) {
            return false;
        }
    }
    true
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::Instant;

    const MODEL_PATH: &str =
        "/Users/sayem/Works/Python/BnSpeechToTextAPI/models/punctuation/punct_47lang/model_int8.onnx";
    const SPM_PATH: &str =
        "/Users/sayem/Works/Python/BnSpeechToTextAPI/models/punctuation/punct_47lang/spe_unigram_64k_lowercase_47lang.model";

    #[test]
    fn pure_rust_punct_engine_matches_python_ort_on_10_sentences_and_benchmarks_latency() {
        if !Path::new(MODEL_PATH).is_file() || !Path::new(SPM_PATH).is_file() {
            return;
        }

        let t_load = Instant::now();
        let engine = PunctEngine::load(MODEL_PATH, SPM_PATH).expect("PunctEngine::load failed");
        let load_ms = t_load.elapsed().as_secs_f64() * 1000.0;

        type ParityVector<'a> = (&'a str, &'a str, &'a [i64], &'a [bool], &'a str);
        let vectors: [ParityVector<'_>; 10] = [
            (
                "bn",
                "আমি আজকে ঢাকায় যাব তুমি কি আমার সাথে যাবে",
                &[0, 0, 0, 0, 0, 0, 0, 2, 2, 0, 0, 0, 0, 0, 3, 0],
                &[false, true, false, false, true, false, false, false, false, false, false, false, false, false, false, true],
                "আমি আজকে ঢাকায় যাব, তুমি কি আমার সাথে যাবে?",
            ),
            (
                "bn",
                "তুমি কেমন আছো ভাই অনেক দিন পর কথা হলো",
                &[0, 9, 0, 0, 0, 0, 0, 0, 0, 3, 0, 0, 0, 0, 9, 0],
                &[false, true, true, false, false, false, false, false, false, true, true, false, false, false, false, true],
                "তুমি কেমন আছো ভাই? অনেক দিন পর কথা হলো।",
            ),
            (
                "bn",
                "বাংলাদেশ ক্রিকেট দল আজ ভালো খেলেছে নাকি হেরেছে বলো তো",
                &[0, 0, 0, 0, 0, 0, 0, 9, 0, 0, 0, 0, 0, 0, 0, 9, 0],
                &[false, true, true, false, false, false, false, false, true, false, false, false, false, false, false, false, true],
                "বাংলাদেশ ক্রিকেট দল আজ ভালো খেলেছে। নাকি হেরেছে বলো তো।",
            ),
            (
                "en",
                "this is a simple test without any punctuation do you agree",
                &[3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 3, 0],
                &[true, true, false, false, false, false, false, false, false, false, false, true, false, false, true],
                "This is a simple test without any punctuation. Do you agree?",
            ),
            (
                "en",
                "how are you doing today I need the API deadline before friday",
                &[0, 0, 0, 0, 0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 1],
                &[true, true, false, false, false, false, false, true, false, false, true, true, false, false, false, false, true, true],
                "How are you doing today? I need the API deadline before Friday.",
            ),
            (
                "bn",
                "আজকে আমরা API deadline নিয়ে মিটিং করব",
                &[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 9, 0],
                &[false, true, false, false, true, true, true, false, false, false, false, false, false, false, false, true],
                "আজকে আমরা API deadline নিয়ে মিটিং করব।",
            ),
            (
                "ar",
                "مرحبا كيف حالك اليوم هل انت بخير",
                &[0, 0, 0, 0, 0, 0, 0, 10, 0, 0, 0, 10, 0],
                &[false, true, false, false, true, false, false, false, false, false, false, false, true],
                "مرحبا كيف حالك اليوم؟ هل انت بخير؟",
            ),
            (
                "hi",
                "आज मैं बाजार जा रहा हूं क्या तुम साथ चलोगे",
                &[0, 0, 0, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 9, 0],
                &[false, true, false, false, false, false, false, false, false, false, false, false, false, false, true],
                "आज मैं बाजार जा रहा हूं, क्या तुम साथ चलोगे।",
            ),
            (
                "en",
                "good morning everyone let us start the meeting now",
                &[1, 0, 2, 0, 0, 0, 0, 0, 0, 1, 1],
                &[true, true, false, false, false, false, false, false, false, false, true],
                "Good morning, everyone let us start the meeting now.",
            ),
            (
                "bn",
                "বিকাল পাঁচটায় দেখা হবে তবে বৃষ্টি হলে যাব না",
                &[0, 0, 0, 0, 0, 0, 0, 9, 0, 0, 0, 0, 0, 9, 0],
                &[false, true, false, false, false, false, false, false, true, false, false, false, false, false, true],
                "বিকাল পাঁচটায় দেখা হবে। তবে বৃষ্টি হলে যাব না।",
            ),
        ];

        for (idx, &(lang, input, exp_post, exp_cap1, exp_text)) in vectors.iter().enumerate() {
            let aligned = engine.tokenizer.encode_with_word_spans(input);
            let mut seq_ids = Vec::with_capacity(aligned.ids.len() + 2);
            seq_ids.push(engine.tokenizer.bos_id() as i64);
            seq_ids.extend(aligned.ids.iter().map(|&id| id as i64));
            seq_ids.push(engine.tokenizer.eos_id() as i64);

            let (post_preds, cap_preds) = engine.run_raw_ids(&seq_ids).expect("run_raw_ids");
            let content_end = seq_ids.len().saturating_sub(1);
            assert_eq!(
                &post_preds[1..content_end],
                &exp_post[1..content_end],
                "post_preds mismatch on T{idx}"
            );

            let cap1: Vec<bool> = (0..seq_ids.len())
                .map(|k| cap_preds[k * 16] || cap_preds[k * 16 + 1])
                .collect();
            assert_eq!(
                &cap1[1..content_end],
                &exp_cap1[1..content_end],
                "cap_preds mismatch on T{idx}"
            );

            let restored = engine.punctuate(input, lang, true, true, true);
            assert_eq!(restored, exp_text, "restored text mismatch on T{idx}");
        }

        // Verify trailing sentence-end suppression when auto_end_sentence = false
        assert_eq!(
            engine.punctuate("আজকে আমরা API deadline নিয়ে মিটিং করব", "bn", false, true, true),
            "আজকে আমরা API deadline নিয়ে মিটিং করব"
        );
        // Verify Urdu is a clean no-op
        assert_eq!(
            engine.punctuate("aaj mausam acha hai", "ur", true, true, true),
            "aaj mausam acha hai"
        );

        // Benchmark single sentence vs 40+ word paragraph latency (both bn encoder-only & en full)
        let single_bn = "আমি আজকে ঢাকায় যাব তুমি কি আমার সাথে যাবে";
        let single_en = "how are you doing today do you agree";
        let para_40 = "আমি আজকে সকালে অফিসে গিয়েছিলাম কিন্তু রাস্তায় অনেক যানজট ছিল তাই পৌঁছাতে একটু দেরি হয়েছে এখন আমরা সবাই মিলে নতুন প্রকল্প নিয়ে আলোচনা করছি তুমি কি বিকেলে আমাদের সাথে যোগ দেবে নাকি কালকে সকালে অফিসে এসে কথা বলবে সেটা আমাকে আজকেই জানাও";
        let wc = para_40.split_whitespace().count();
        assert!(wc >= 40, "paragraph word count={wc}");

        let t_single_bn = Instant::now();
        let _ = engine.punctuate(single_bn, "bn", true, true, true);
        let single_bn_ms = t_single_bn.elapsed().as_secs_f64() * 1000.0;

        let t_single_en = Instant::now();
        let _ = engine.punctuate(single_en, "en", true, true, true);
        let single_en_ms = t_single_en.elapsed().as_secs_f64() * 1000.0;

        let t_para_bn = Instant::now();
        let out_para = engine.punctuate(para_40, "bn", true, true, true);
        let para_bn_ms = t_para_bn.elapsed().as_secs_f64() * 1000.0;

        let en_40 = "i went to the office this morning but there was heavy traffic on the road so i arrived a bit late now we are all discussing the new project together will you join us in the afternoon or talk tomorrow";
        let t_para_en = Instant::now();
        let _ = engine.punctuate(en_40, "en", true, true, true);
        let para_en_ms = t_para_en.elapsed().as_secs_f64() * 1000.0;

        println!(
            "PunctEngine pure-rust load={load_ms:.1}ms | bn_single={single_bn_ms:.2}ms | en_single={single_en_ms:.2}ms | bn_{wc}w_para={para_bn_ms:.2}ms | en_40w_para={para_en_ms:.2}ms | out={out_para}"
        );
    }
}
