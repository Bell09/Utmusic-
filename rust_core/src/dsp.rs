use std::f32::consts::PI;
use std::sync::{Arc, Mutex};

use rustfft::num_complex::Complex;
use rustfft::{Fft, FftPlanner};

pub const SPECTRUM_BAR_COUNT: usize = 21;
const FFT_SIZE: usize = 512;

const EQ_FREQUENCIES_HZ: [f32; 7] = [60.0, 170.0, 400.0, 1000.0, 2400.0, 6000.0, 14000.0];
const SPECTRUM_CENTERS_HZ: [f32; SPECTRUM_BAR_COUNT] = [
    50.0, 65.0, 90.0, 125.0, 170.0, 230.0, 310.0,
    400.0, 540.0, 730.0, 1000.0, 1380.0, 1850.0, 2400.0,
    3200.0, 4300.0, 6000.0, 7800.0, 9800.0, 12000.0, 14500.0,
];

#[derive(Debug, Clone, Copy, uniffi::Enum)]
pub enum CrossfadeCurveNative {
    EqualPower,
    Smooth,
    Linear,
}

#[derive(Debug, Clone, Copy, uniffi::Record)]
pub struct CrossfadeGains {
    pub outgoing: f32,
    pub incoming: f32,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct DspParams {
    pub eq_enabled: bool,
    /// 7-band EQ gain in dB (-12.0 .. +12.0) for 60Hz..14kHz.
    pub eq_bands_db: Vec<f32>,
    /// Reverb wet amount in 0.0 .. 1.0.
    pub reverb_mix: f32,
    /// Low-pass muffle amount in 0.0 .. 1.0.
    pub muffle_amount: f32,
    /// 8D spatial auto-panning depth in 0.0 .. 1.0.
    pub spatial_pan_depth: f32,
    /// Stereo balance in -1.0 (left) .. +1.0 (right).
    pub balance: f32,
}

impl Default for DspParams {
    fn default() -> Self {
        Self {
            eq_enabled: false,
            eq_bands_db: vec![0.0; 7],
            reverb_mix: 0.0,
            muffle_amount: 0.0,
            spatial_pan_depth: 0.0,
            balance: 0.0,
        }
    }
}

#[derive(Debug, Clone, Copy)]
struct Biquad {
    b0: f32,
    b1: f32,
    b2: f32,
    a1: f32,
    a2: f32,
    z1_l: f32,
    z2_l: f32,
    z1_r: f32,
    z2_r: f32,
}

impl Biquad {
    fn identity() -> Self {
        Self {
            b0: 1.0,
            b1: 0.0,
            b2: 0.0,
            a1: 0.0,
            a2: 0.0,
            z1_l: 0.0,
            z2_l: 0.0,
            z1_r: 0.0,
            z2_r: 0.0,
        }
    }

    fn reset(&mut self) {
        self.z1_l = 0.0;
        self.z2_l = 0.0;
        self.z1_r = 0.0;
        self.z2_r = 0.0;
    }

    fn set_peaking(&mut self, sample_rate: f32, freq_hz: f32, q: f32, gain_db: f32) {
        let clamped_freq = freq_hz.clamp(20.0, sample_rate * 0.45);
        let a = 10.0_f32.powf(gain_db.clamp(-12.0, 12.0) / 40.0);
        let omega = 2.0 * PI * clamped_freq / sample_rate;
        let sn = omega.sin();
        let cs = omega.cos();
        let alpha = sn / (2.0 * q.max(0.1));

        let b0 = 1.0 + alpha * a;
        let b1 = -2.0 * cs;
        let b2 = 1.0 - alpha * a;
        let a0 = 1.0 + alpha / a;
        let a1 = -2.0 * cs;
        let a2 = 1.0 - alpha / a;

        self.b0 = b0 / a0;
        self.b1 = b1 / a0;
        self.b2 = b2 / a0;
        self.a1 = a1 / a0;
        self.a2 = a2 / a0;
    }

    fn set_lowpass(&mut self, sample_rate: f32, cutoff_hz: f32, q: f32) {
        let clamped = cutoff_hz.clamp(80.0, sample_rate * 0.46);
        let omega = 2.0 * PI * clamped / sample_rate;
        let sn = omega.sin();
        let cs = omega.cos();
        let alpha = sn / (2.0 * q.max(0.1));

        let b0 = (1.0 - cs) * 0.5;
        let b1 = 1.0 - cs;
        let b2 = (1.0 - cs) * 0.5;
        let a0 = 1.0 + alpha;
        let a1 = -2.0 * cs;
        let a2 = 1.0 - alpha;

        self.b0 = b0 / a0;
        self.b1 = b1 / a0;
        self.b2 = b2 / a0;
        self.a1 = a1 / a0;
        self.a2 = a2 / a0;
    }

    #[inline]
    fn process_stereo(&mut self, left: f32, right: f32) -> (f32, f32) {
        let out_l = self.b0 * left + self.z1_l;
        self.z1_l = self.b1 * left - self.a1 * out_l + self.z2_l;
        self.z2_l = self.b2 * left - self.a2 * out_l;

        let out_r = self.b0 * right + self.z1_r;
        self.z1_r = self.b1 * right - self.a1 * out_r + self.z2_r;
        self.z2_r = self.b2 * right - self.a2 * out_r;

        (out_l, out_r)
    }
}

struct CombLine {
    buf: Vec<f32>,
    idx: usize,
    feedback: f32,
}

impl CombLine {
    fn new(delay_samples: usize, feedback: f32) -> Self {
        Self {
            buf: vec![0.0; delay_samples.max(1)],
            idx: 0,
            feedback,
        }
    }

    fn reset(&mut self) {
        self.buf.fill(0.0);
        self.idx = 0;
    }

    #[inline]
    fn process(&mut self, input: f32) -> f32 {
        let delayed = self.buf[self.idx];
        self.buf[self.idx] = (input + delayed * self.feedback).clamp(-4.0, 4.0);
        self.idx = (self.idx + 1) % self.buf.len();
        delayed
    }
}

struct DspState {
    sample_rate: f32,
    channels: usize,
    params: DspParams,
    eq_filters: [Biquad; 7],
    muffle_filter: Biquad,
    comb_l: [CombLine; 2],
    comb_r: [CombLine; 2],
    pan_phase: f32,
    hann: Vec<f32>,
    fft_window: Vec<f32>,
    fft_pos: usize,
    fft_scratch: Vec<Complex<f32>>,
    fft: Arc<dyn Fft<f32>>,
    spectrum: [f32; SPECTRUM_BAR_COUNT],
}

impl DspState {
    fn new(sample_rate_hz: u32, channels: u16) -> Self {
        let sr = (sample_rate_hz.max(8_000)) as f32;
        let ch = (channels.max(1)) as usize;
        let mut planner = FftPlanner::<f32>::new();
        let fft = planner.plan_fft_forward(FFT_SIZE);

        let hann = (0..FFT_SIZE)
            .map(|i| 0.54 - 0.46 * (2.0 * PI * i as f32 / (FFT_SIZE - 1) as f32).cos())
            .collect();

        let d1 = ((sr * 0.0297) as usize).max(16);
        let d2 = ((sr * 0.0371) as usize).max(16);

        let mut state = Self {
            sample_rate: sr,
            channels: ch,
            params: DspParams::default(),
            eq_filters: [Biquad::identity(); 7],
            muffle_filter: Biquad::identity(),
            comb_l: [CombLine::new(d1, 0.72), CombLine::new(d2, 0.68)],
            comb_r: [CombLine::new(d1 + 23, 0.72), CombLine::new(d2 + 19, 0.68)],
            pan_phase: 0.0,
            hann,
            fft_window: vec![0.0; FFT_SIZE],
            fft_pos: 0,
            fft_scratch: vec![Complex::new(0.0, 0.0); FFT_SIZE],
            fft,
            spectrum: [0.0; SPECTRUM_BAR_COUNT],
        };
        state.rebuild_filters();
        state
    }

    fn rebuild_filters(&mut self) {
        for (idx, freq) in EQ_FREQUENCIES_HZ.iter().enumerate() {
            let db = self.params.eq_bands_db.get(idx).copied().unwrap_or(0.0);
            self.eq_filters[idx].set_peaking(self.sample_rate, *freq, 1.15, db);
        }
        let muffle = self.params.muffle_amount.clamp(0.0, 1.0);
        // Smooth perceptual sweep from 20 kHz down to 450 Hz.
        let cutoff = 20_000.0 * (450.0_f32 / 20_000.0).powf(muffle);
        self.muffle_filter.set_lowpass(self.sample_rate, cutoff, 0.707);
    }

    fn reset(&mut self) {
        for f in &mut self.eq_filters {
            f.reset();
        }
        self.muffle_filter.reset();
        for c in &mut self.comb_l {
            c.reset();
        }
        for c in &mut self.comb_r {
            c.reset();
        }
        self.fft_window.fill(0.0);
        self.fft_pos = 0;
        self.pan_phase = 0.0;
        self.spectrum = [0.0; SPECTRUM_BAR_COUNT];
    }

    fn compute_fft_spectrum(&mut self) {
        for i in 0..FFT_SIZE {
            self.fft_scratch[i] = Complex::new(self.fft_window[i] * self.hann[i], 0.0);
        }
        self.fft.process(&mut self.fft_scratch);

        let inv_n = 1.0 / FFT_SIZE as f32;
        let max_bin = FFT_SIZE / 2 - 1;
        for (k, center_hz) in SPECTRUM_CENTERS_HZ.iter().enumerate() {
            let bin = ((center_hz * FFT_SIZE as f32) / self.sample_rate)
                .round()
                .clamp(1.0, max_bin as f32) as usize;
            let lo = bin.saturating_sub(1).max(1);
            let hi = (bin + 1).min(max_bin);
            let mut sum = 0.0;
            let mut count = 0.0;
            for b in lo..=hi {
                sum += self.fft_scratch[b].norm() * inv_n;
                count += 1.0;
            }
            let mag = if count > 0.0 { sum / count } else { 0.0 };
            let tilt = 1.0 + (k as f32 / SPECTRUM_BAR_COUNT as f32) * 2.8;
            let scaled = (1.0 + mag * 38.0 * tilt).ln() / 10.0_f32.ln();
            let prev = self.spectrum[k];
            // Smooth attack/decay for fluid visualizer bars.
            let target = scaled.clamp(0.0, 1.0);
            self.spectrum[k] = if target > prev {
                prev + (target - prev) * 0.65
            } else {
                prev + (target - prev) * 0.28
            };
        }
    }

    fn process_pcm16_le(&mut self, mut bytes: Vec<u8>) -> Vec<u8> {
        let ch = self.channels.max(1);
        let frame_bytes = ch * 2;
        let frames = bytes.len() / frame_bytes;
        if frames == 0 {
            return bytes;
        }

        let eq_on = self.params.eq_enabled;
        let muffle_on = self.params.muffle_amount > 0.01;
        let reverb_mix = self.params.reverb_mix.clamp(0.0, 1.0) * 0.45;
        let spatial_depth = self.params.spatial_pan_depth.clamp(0.0, 1.0);
        let bal = self.params.balance.clamp(-1.0, 1.0);
        let bal_l = if bal > 0.0 { 1.0 - bal } else { 1.0 };
        let bal_r = if bal < 0.0 { 1.0 + bal } else { 1.0 };
        let phase_inc = (2.0 * PI * 0.18) / self.sample_rate; // ~5.5s smooth 8D orbit

        for f in 0..frames {
            let base = f * frame_bytes;
            let mut l = i16::from_le_bytes([bytes[base], bytes[base + 1]]) as f32 / 32768.0;
            let mut r = if ch >= 2 {
                i16::from_le_bytes([bytes[base + 2], bytes[base + 3]]) as f32 / 32768.0
            } else {
                l
            };

            if eq_on {
                for filt in &mut self.eq_filters {
                    let (nl, nr) = filt.process_stereo(l, r);
                    l = nl;
                    r = nr;
                }
            }

            if muffle_on {
                let (nl, nr) = self.muffle_filter.process_stereo(l, r);
                l = nl;
                r = nr;
            }

            if reverb_mix > 0.001 {
                let wet_l = (self.comb_l[0].process(l) + self.comb_l[1].process(l)) * 0.5;
                let wet_r = (self.comb_r[0].process(r) + self.comb_r[1].process(r)) * 0.5;
                l = l * (1.0 - reverb_mix * 0.5) + wet_l * reverb_mix;
                r = r * (1.0 - reverb_mix * 0.5) + wet_r * reverb_mix;
            }

            if ch >= 2 && spatial_depth > 0.01 {
                let pan = self.pan_phase.sin() * spatial_depth;
                self.pan_phase = (self.pan_phase + phase_inc) % (2.0 * PI);
                let g_l = ((1.0 - pan) * 0.5 + 0.5).clamp(0.25, 1.0);
                let g_r = ((1.0 + pan) * 0.5 + 0.5).clamp(0.25, 1.0);
                l *= g_l;
                r *= g_r;
            }

            if ch >= 2 {
                l *= bal_l;
                r *= bal_r;
            }

            let out_l = (l.clamp(-1.0, 1.0) * 32767.0) as i16;
            let out_r = (r.clamp(-1.0, 1.0) * 32767.0) as i16;

            let l_bytes = out_l.to_le_bytes();
            bytes[base] = l_bytes[0];
            bytes[base + 1] = l_bytes[1];
            if ch >= 2 {
                let r_bytes = out_r.to_le_bytes();
                bytes[base + 2] = r_bytes[0];
                bytes[base + 3] = r_bytes[1];
            }

            let mono = if ch >= 2 { (l + r) * 0.5 } else { l };
            self.fft_window[self.fft_pos] = mono;
            self.fft_pos += 1;
            if self.fft_pos >= FFT_SIZE {
                self.compute_fft_spectrum();
                self.fft_pos = 0;
            }
        }

        bytes
    }
}

#[derive(uniffi::Object)]
pub struct DspEngine {
    inner: Mutex<DspState>,
}

#[uniffi::export]
impl DspEngine {
    #[uniffi::constructor]
    pub fn new(sample_rate_hz: u32, channels: u16) -> Arc<Self> {
        Arc::new(Self {
            inner: Mutex::new(DspState::new(sample_rate_hz, channels)),
        })
    }

    pub fn update_params(&self, params: DspParams) {
        if let Ok(mut guard) = self.inner.lock() {
            guard.params = params;
            guard.rebuild_filters();
        }
    }

    pub fn reconfigure(&self, sample_rate_hz: u32, channels: u16) {
        if let Ok(mut guard) = self.inner.lock() {
            guard.sample_rate = (sample_rate_hz.max(8_000)) as f32;
            guard.channels = (channels.max(1)) as usize;
            guard.reset();
            guard.rebuild_filters();
        }
    }

    pub fn process_pcm16_le(&self, pcm_bytes: Vec<u8>) -> Vec<u8> {
        match self.inner.lock() {
            Ok(mut guard) => guard.process_pcm16_le(pcm_bytes),
            Err(_) => pcm_bytes,
        }
    }

    pub fn spectrum_snapshot(&self) -> Vec<f32> {
        match self.inner.lock() {
            Ok(guard) => guard.spectrum.to_vec(),
            Err(_) => vec![0.0; SPECTRUM_BAR_COUNT],
        }
    }

    pub fn reset(&self) {
        if let Ok(mut guard) = self.inner.lock() {
            guard.reset();
        }
    }
}

#[uniffi::export]
pub fn compute_crossfade_gains(progress: f32, curve: CrossfadeCurveNative) -> CrossfadeGains {
    let p = progress.clamp(0.0, 1.0);
    let (outgoing, incoming) = match curve {
        CrossfadeCurveNative::EqualPower => {
            let angle = p * (PI * 0.5);
            (angle.cos().clamp(0.0, 1.0), angle.sin().clamp(0.0, 1.0))
        }
        CrossfadeCurveNative::Smooth => {
            let s = p * p * (3.0 - 2.0 * p);
            ((1.0 - s).clamp(0.0, 1.0), s.clamp(0.0, 1.0))
        }
        CrossfadeCurveNative::Linear => ((1.0 - p).clamp(0.0, 1.0), p.clamp(0.0, 1.0)),
    };
    CrossfadeGains { outgoing, incoming }
}
