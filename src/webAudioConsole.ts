export interface ConsoleTelemetry {
  inputPeakDbfs: number;
  outputPeakDbfs: number;
  compGrDb: number;
  deEsserGrDb: number;
  shortLufs: number;
  integratedLufs: number;
  agcGainDb: number;
  gateThresholdDb: number;
  hpfHz: number;
  gateOpen: boolean;
  singingConfidence: number;
  activeReverbMix: number;
  activeDelayMix: number;
  healthStatus: 'OPTIMAL - SUARA JERNIH' | 'SINYAL TINGGI - TURUNKAN MIC' | 'FEEDBACK DITEKAN';
  rawBands: number[];
  procBands: number[];
  eqCurve: number[];
  notchFreqs: number[];
}

export interface BluetoothDeviceLike {
  id: string;
  name?: string;
  gatt?: {
    connected: boolean;
    connect: () => Promise<{
      disconnect: () => void;
    }>;
    disconnect: () => void;
  };
  addEventListener?: (type: string, listener: () => void) => void;
  removeEventListener?: (type: string, listener: () => void) => void;
}

export type AudioContextWithSink = AudioContext & {
  sinkId?: string;
  setSinkId?: (sinkId: string) => Promise<void>;
};

export class WebConsoleAudioEngine {
  private ctx: AudioContext | null = null;
  private rawAnalyser: AnalyserNode | null = null;
  private procAnalyser: AnalyserNode | null = null;
  private micTrimGain: GainNode | null = null;
  private micHpfFilter: BiquadFilterNode | null = null;
  private micPresenceFilter: BiquadFilterNode | null = null;
  private micCompressor: DynamicsCompressorNode | null = null;
  private micMonitorGain: GainNode | null = null;
  private micMonitorMasterGain: GainNode | null = null;
  private micFxSendGain: GainNode | null = null;
  private masterGain: GainNode | null = null;
  private soundboardGain: GainNode | null = null;
  private vocalCutFilter: BiquadFilterNode | null = null;
  private reverbConvolver: ConvolverNode | null = null;
  private fxWetGain: GainNode | null = null;
  private micStream: MediaStream | null = null;
  private micSource: MediaStreamAudioSourceNode | null = null;
  private padBuffers: (AudioBuffer | null)[] = new Array(8).fill(null);
  private activePadSources: (AudioBufferSourceNode | null)[] = new Array(8).fill(null);
  private padLoopFlags: boolean[] = [false, false, false, false, false, true, false, false];
  private isLiveMic = false;
  private micMonitorEnabled = false;
  private micMonitorLevel = 0.85;
  private micMonitorConnected = false;
  private currentMasterGainVal = 0.9;
  private currentMicTrimDb = 0;
  private currentHpfHz = 92;
  private currentVocalCut = false;
  private currentFxMixVal = 0.26;
  private currentFxEnabled = true;
  private currentVocalMuted = false;
  private currentPowerOn = true;
  private simPhase = 0;
  private currentPitchSemitones = 0;
  private currentBgmGain = 0.78;

  async ensureContext(): Promise<AudioContext> {
    if (!this.ctx) {
      this.ctx = new AudioContext({ sampleRate: 48000, latencyHint: 'interactive' });
      this.rawAnalyser = this.ctx.createAnalyser();
      this.rawAnalyser.fftSize = 1024;
      this.procAnalyser = this.ctx.createAnalyser();
      this.procAnalyser.fftSize = 1024;

      this.micTrimGain = this.ctx.createGain();
      this.micTrimGain.gain.value = Math.pow(10, Math.max(-24, Math.min(12, this.currentMicTrimDb)) / 20);
      this.micTrimGain.connect(this.rawAnalyser);

      // Processed Microphone Monitor DSP Chain (HPF -> Presence EQ -> Compressor -> Monitor Gain)
      this.micHpfFilter = this.ctx.createBiquadFilter();
      this.micHpfFilter.type = 'highpass';
      this.micHpfFilter.frequency.value = Math.max(40, Math.min(200, this.currentHpfHz));

      this.micPresenceFilter = this.ctx.createBiquadFilter();
      this.micPresenceFilter.type = 'peaking';
      this.micPresenceFilter.frequency.value = 3200;
      this.micPresenceFilter.Q.value = 1.0;
      this.micPresenceFilter.gain.value = this.currentFxEnabled ? 2.4 : 0;

      this.micCompressor = this.ctx.createDynamicsCompressor();
      this.micCompressor.threshold.value = -22;
      this.micCompressor.knee.value = 16;
      this.micCompressor.ratio.value = 3.5;
      this.micCompressor.attack.value = 0.004;
      this.micCompressor.release.value = 0.14;

      this.micMonitorGain = this.ctx.createGain();
      this.micMonitorGain.gain.value = 0; // Default OFF for safety

      this.micMonitorMasterGain = this.ctx.createGain();
      this.micMonitorMasterGain.gain.value = this.currentMasterGainVal;

      this.micFxSendGain = this.ctx.createGain();
      this.micFxSendGain.gain.value = 0;

      this.micTrimGain.connect(this.micHpfFilter);
      this.micHpfFilter.connect(this.micPresenceFilter);
      this.micPresenceFilter.connect(this.micCompressor);

      this.masterGain = this.ctx.createGain();
      this.masterGain.gain.value = this.currentMasterGainVal;

      this.vocalCutFilter = this.ctx.createBiquadFilter();
      this.vocalCutFilter.type = 'peaking';
      this.vocalCutFilter.frequency.value = 1150;
      this.vocalCutFilter.Q.value = 0.95;
      this.vocalCutFilter.gain.value = this.currentVocalCut ? -13.5 : 0;

      this.soundboardGain = this.ctx.createGain();
      this.soundboardGain.gain.value = this.currentBgmGain;

      this.reverbConvolver = this.ctx.createConvolver();
      this.reverbConvolver.buffer = this.createImpulseResponse(1.65, 2.8);

      this.fxWetGain = this.ctx.createGain();
      this.fxWetGain.gain.value = this.currentFxMixVal;

      this.soundboardGain.connect(this.vocalCutFilter);
      this.vocalCutFilter.connect(this.masterGain);
      this.vocalCutFilter.connect(this.reverbConvolver);
      this.reverbConvolver.connect(this.fxWetGain);
      this.fxWetGain.connect(this.masterGain);

      this.masterGain.connect(this.procAnalyser);
      this.micMonitorGain.connect(this.micMonitorMasterGain);
      this.micMonitorMasterGain.connect(this.procAnalyser);
      this.procAnalyser.connect(this.ctx.destination);

      this.syncMicMonitorRouting();
      this.generateDefaultPadBuffers();
    }
    if (this.ctx.state === 'suspended') {
      await this.ctx.resume();
    }
    return this.ctx;
  }

  private createImpulseResponse(durationSec: number, decay: number): AudioBuffer {
    const ctx = this.ctx!;
    const length = Math.floor(ctx.sampleRate * durationSec);
    const impulse = ctx.createBuffer(2, length, ctx.sampleRate);
    for (let ch = 0; ch < 2; ch++) {
      const data = impulse.getChannelData(ch);
      for (let i = 0; i < length; i++) {
        data[i] = (Math.random() * 2 - 1) * Math.pow(1 - i / length, decay);
      }
    }
    return impulse;
  }

  async toggleLiveMic(): Promise<boolean> {
    const ctx = await this.ensureContext();
    if (this.isLiveMic) {
      this.micStream?.getTracks().forEach((t) => t.stop());
      this.micSource?.disconnect();
      this.micSource = null;
      this.micStream = null;
      this.isLiveMic = false;
      this.micMonitorEnabled = false;
      this.syncMicMonitorRouting();
      return false;
    }

    const stream = await navigator.mediaDevices.getUserMedia({
      audio: {
        echoCancellation: false,
        noiseSuppression: false,
        autoGainControl: false,
        sampleRate: 48000,
      },
    });
    this.micStream = stream;
    this.micSource = ctx.createMediaStreamSource(stream);
    if (this.micTrimGain) {
      this.micSource.connect(this.micTrimGain);
    } else if (this.rawAnalyser) {
      this.micSource.connect(this.rawAnalyser);
    }
    this.isLiveMic = true;
    this.syncMicMonitorRouting();
    return true;
  }

  async ensureLiveMic(): Promise<boolean> {
    if (this.isLiveMic) return true;
    const ctx = await this.ensureContext();
    const stream = await navigator.mediaDevices.getUserMedia({
      audio: {
        echoCancellation: false,
        noiseSuppression: false,
        autoGainControl: false,
        sampleRate: 48000,
      },
    });
    this.micStream = stream;
    this.micSource = ctx.createMediaStreamSource(stream);
    if (this.micTrimGain) {
      this.micSource.connect(this.micTrimGain);
    } else if (this.rawAnalyser) {
      this.micSource.connect(this.rawAnalyser);
    }
    this.isLiveMic = true;
    this.syncMicMonitorRouting();
    return true;
  }

  private syncMicMonitorRouting() {
    if (!this.ctx || !this.micCompressor || !this.micMonitorGain || !this.micFxSendGain || !this.reverbConvolver) {
      return;
    }
    const shouldRoute = this.micMonitorEnabled && this.currentPowerOn && !this.currentVocalMuted;
    const now = this.ctx.currentTime;

    if (shouldRoute) {
      if (!this.micMonitorConnected) {
        this.micCompressor.connect(this.micMonitorGain);
        this.micCompressor.connect(this.micFxSendGain);
        this.micFxSendGain.connect(this.reverbConvolver);
        this.micMonitorConnected = true;
      }
      this.micMonitorGain.gain.setTargetAtTime(this.micMonitorLevel, now, 0.02);
      const fxSend = this.currentFxEnabled ? Math.min(0.9, this.currentFxMixVal * 1.15) * this.micMonitorLevel : 0;
      this.micFxSendGain.gain.setTargetAtTime(fxSend, now, 0.02);
    } else {
      this.micMonitorGain.gain.setTargetAtTime(0, now, 0.015);
      this.micFxSendGain.gain.setTargetAtTime(0, now, 0.015);
      if (this.micMonitorConnected) {
        try {
          this.micCompressor.disconnect(this.micMonitorGain);
          this.micCompressor.disconnect(this.micFxSendGain);
          this.micFxSendGain.disconnect(this.reverbConvolver);
        } catch {
          // ignore already disconnected nodes
        }
        this.micMonitorConnected = false;
      }
    }
  }

  async setMicMonitor(enabled: boolean, level?: number): Promise<{ active: boolean; micConnected: boolean }> {
    this.micMonitorEnabled = enabled;
    if (typeof level === 'number') {
      this.micMonitorLevel = Math.max(0, Math.min(1.5, level));
    }
    if (enabled) {
      await this.ensureLiveMic();
    } else if (this.ctx) {
      this.syncMicMonitorRouting();
    }
    this.syncMicMonitorRouting();
    return { active: this.micMonitorEnabled, micConnected: this.isLiveMic };
  }

  setMicMonitorLevel(level: number) {
    this.micMonitorLevel = Math.max(0, Math.min(1.5, level));
    this.syncMicMonitorRouting();
  }

  setMicProcessingState(opts: { hpfHz?: number; fxEnabled?: boolean; vocalMuted?: boolean; powerOn?: boolean }) {
    if (typeof opts.hpfHz === 'number') {
      this.currentHpfHz = Math.max(40, Math.min(200, opts.hpfHz));
      if (this.micHpfFilter && this.ctx) {
        this.micHpfFilter.frequency.setTargetAtTime(this.currentHpfHz, this.ctx.currentTime, 0.02);
      }
    }
    if (typeof opts.fxEnabled === 'boolean') {
      this.currentFxEnabled = opts.fxEnabled;
      if (this.micPresenceFilter && this.ctx) {
        this.micPresenceFilter.gain.setTargetAtTime(opts.fxEnabled ? 2.4 : 0, this.ctx.currentTime, 0.02);
      }
    }
    if (typeof opts.vocalMuted === 'boolean') {
      this.currentVocalMuted = opts.vocalMuted;
    }
    if (typeof opts.powerOn === 'boolean') {
      this.currentPowerOn = opts.powerOn;
    }
    this.syncMicMonitorRouting();
  }

  setMicTrimDb(db: number) {
    this.currentMicTrimDb = Math.max(-24, Math.min(12, db));
    if (this.micTrimGain && this.ctx) {
      const linear = Math.pow(10, this.currentMicTrimDb / 20);
      this.micTrimGain.gain.setTargetAtTime(linear, this.ctx.currentTime, 0.02);
    }
  }

  setFxMix(mix: number) {
    this.currentFxMixVal = Math.max(0, Math.min(0.85, mix));
    if (this.fxWetGain && this.ctx) {
      this.fxWetGain.gain.setTargetAtTime(this.currentFxMixVal, this.ctx.currentTime, 0.02);
    }
    this.syncMicMonitorRouting();
  }

  setMasterGain(gain: number) {
    this.currentMasterGainVal = Math.max(0, gain);
    if (this.masterGain && this.ctx) {
      this.masterGain.gain.setTargetAtTime(this.currentMasterGainVal, this.ctx.currentTime, 0.02);
    }
    if (this.micMonitorMasterGain && this.ctx) {
      this.micMonitorMasterGain.gain.setTargetAtTime(this.currentMasterGainVal, this.ctx.currentTime, 0.02);
    }
  }

  setSoundboardGain(gain: number) {
    this.currentBgmGain = Math.max(0, gain);
    if (this.soundboardGain && this.ctx) {
      this.soundboardGain.gain.setTargetAtTime(this.currentBgmGain, this.ctx.currentTime, 0.02);
    }
  }

  setKaraokeVocalCut(enabled: boolean) {
    this.currentVocalCut = enabled;
    if (this.vocalCutFilter && this.ctx) {
      this.vocalCutFilter.gain.setTargetAtTime(enabled ? -13.5 : 0, this.ctx.currentTime, 0.03);
    }
  }

  setKaraokePitchSemitones(semitones: number) {
    this.currentPitchSemitones = Math.max(-6, Math.min(6, semitones));
    const rate = Math.pow(2, this.currentPitchSemitones / 12);
    this.activePadSources.forEach((src) => {
      if (src && this.ctx) {
        src.playbackRate.setTargetAtTime(rate, this.ctx.currentTime, 0.02);
      }
    });
  }

  supportsAudioSinkSelection(): boolean {
    if (typeof AudioContext === 'undefined') return false;
    return 'setSinkId' in AudioContext.prototype;
  }

  async listAudioOutputs(): Promise<MediaDeviceInfo[]> {
    if (!navigator.mediaDevices?.enumerateDevices) return [];
    const devices = await navigator.mediaDevices.enumerateDevices();
    return devices.filter((d) => d.kind === 'audiooutput');
  }

  async setAudioOutputSink(deviceId: string): Promise<{ ok: boolean; error?: string }> {
    try {
      const ctx = (await this.ensureContext()) as AudioContextWithSink;
      if (typeof ctx.setSinkId !== 'function') {
        return {
          ok: false,
          error: 'Browser belum mendukung setSinkId. Atur output speaker lewat Pengaturan Bluetooth perangkat.',
        };
      }
      await ctx.setSinkId(deviceId);
      return { ok: true };
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Gagal memindahkan output audio';
      return { ok: false, error: msg };
    }
  }

  setPadLoop(idx: number, loop: boolean) {
    this.padLoopFlags[idx] = loop;
    const active = this.activePadSources[idx];
    if (active) active.loop = loop;
  }

  async importPadFile(idx: number, file: File) {
    const ctx = await this.ensureContext();
    const arr = await file.arrayBuffer();
    const decoded = await ctx.decodeAudioData(arr);
    this.padBuffers[idx] = decoded;
  }

  async triggerPad(idx: number): Promise<boolean> {
    const ctx = await this.ensureContext();
    const existing = this.activePadSources[idx];
    if (existing && this.padLoopFlags[idx]) {
      try {
        existing.stop();
      } catch {
        // ignore stopped source
      }
      this.activePadSources[idx] = null;
      return false;
    }
    if (existing) {
      try {
        existing.stop();
      } catch {
        // ignore
      }
    }
    const buf = this.padBuffers[idx];
    if (!buf || !this.soundboardGain) return false;
    const src = ctx.createBufferSource();
    src.buffer = buf;
    src.loop = this.padLoopFlags[idx];
    src.playbackRate.value = Math.pow(2, this.currentPitchSemitones / 12);
    src.connect(this.soundboardGain);
    src.onended = () => {
      if (this.activePadSources[idx] === src) {
        this.activePadSources[idx] = null;
      }
    };
    src.start();
    this.activePadSources[idx] = src;
    return true;
  }

  fadeOutAllPads() {
    if (!this.ctx || !this.soundboardGain) return;
    const now = this.ctx.currentTime;
    const targetRestore = this.currentBgmGain || 0.78;
    const curGain = this.soundboardGain.gain.value;
    this.soundboardGain.gain.setValueAtTime(curGain, now);
    this.soundboardGain.gain.linearRampToValueAtTime(0.001, now + 0.5);
    window.setTimeout(() => {
      this.activePadSources.forEach((src, i) => {
        if (src) {
          try {
            src.stop();
          } catch {
            // ignore
          }
          this.activePadSources[i] = null;
        }
      });
      if (this.ctx && this.soundboardGain) {
        this.soundboardGain.gain.setValueAtTime(targetRestore, this.ctx.currentTime);
      }
    }, 520);
  }

  getPlayingMask(): number {
    let mask = 0;
    for (let i = 0; i < 8; i++) {
      if (this.activePadSources[i]) mask |= 1 << i;
    }
    return mask;
  }

  private generateDefaultPadBuffers() {
    if (!this.ctx) return;
    const sr = this.ctx.sampleRate;
    const makeBuffer = (secs: number, fn: (t: number, i: number) => [number, number]) => {
      const frames = Math.floor(sr * secs);
      const buf = this.ctx!.createBuffer(2, frames, sr);
      const ch0 = buf.getChannelData(0);
      const ch1 = buf.getChannelData(1);
      for (let i = 0; i < frames; i++) {
        const [l, r] = fn(i / sr, i);
        ch0[i] = l;
        ch1[i] = r;
      }
      return buf;
    };

    this.padBuffers[0] = makeBuffer(0.75, (t) => {
      const env = t < 0.02 ? t / 0.02 : Math.exp(-(t - 0.02) * 3.8);
      const s = (Math.sin(2 * Math.PI * 370 * t) + 0.7 * Math.sin(2 * Math.PI * 466 * t)) * 0.22 * env;
      return [s, s];
    });
    this.padBuffers[1] = makeBuffer(1.4, (t) => {
      const env = Math.sin(Math.PI * (t / 1.4));
      return [(Math.random() * 2 - 1) * 0.14 * env, (Math.random() * 2 - 1) * 0.14 * env];
    });
    this.padBuffers[2] = makeBuffer(0.5, (t) => {
      const hit1 = t < 0.15 ? Math.exp(-t * 30) * Math.sin(2 * Math.PI * 420 * t) : 0;
      const hit2 = t > 0.2 ? Math.exp(-(t - 0.2) * 28) * Math.sin(2 * Math.PI * 690 * (t - 0.2)) : 0;
      const s = (hit1 + hit2) * 0.35;
      return [s, s];
    });
    this.padBuffers[3] = makeBuffer(1.0, (t) => {
      const s = (Math.exp(-t * 4.5) * Math.sin(2 * Math.PI * 880 * t) +
        (t > 0.14 ? Math.exp(-(t - 0.14) * 4) * Math.sin(2 * Math.PI * 1318 * (t - 0.14)) : 0)) * 0.24;
      return [s, s];
    });
    this.padBuffers[4] = makeBuffer(0.9, (t) => {
      const f = 130 * Math.exp(-t * 2.8) + 40;
      const s = Math.sin(2 * Math.PI * f * t) * Math.exp(-t * 2.5) * 0.4;
      return [s, s];
    });
    this.padBuffers[5] = makeBuffer(4.0, (t) => {
      const chords = [261.63, 329.63, 392.0, 493.88];
      let sum = 0;
      for (const f of chords) sum += Math.sin(2 * Math.PI * f * t);
      const env = 0.55 + 0.45 * Math.sin((2 * Math.PI * t) / 4.0);
      return [sum * 0.045 * env, sum * 0.045 * env];
    });
    this.padBuffers[6] = makeBuffer(0.85, (t) => {
      const gate = (t % 0.28) < 0.1 ? 1 : 0;
      const freq = t > 0.56 ? 1046.5 : 523.25;
      const s = Math.sin(2 * Math.PI * freq * t) * gate * 0.22;
      return [s, s];
    });
    this.padBuffers[7] = makeBuffer(1.6, (t) => {
      const env = Math.sin(Math.PI * (t / 1.6));
      const s = (Math.sin(2 * Math.PI * 220 * t) + 0.6 * Math.sin(2 * Math.PI * 330 * t)) * 0.15 * env;
      return [s, s];
    });
  }

  sampleTelemetry(params: {
    enginePowerOn: boolean;
    fxEqEnabled: boolean;
    autopilot: boolean;
    vocalMute: boolean;
    eqDb: number[];
    hpfHz: number;
    reverbMix: number;
    delayMix: number;
    micTrimDb: number;
    bgmGain: number;
    masterGain: number;
    karaokePlaying: boolean;
    karaokeVocalCut: boolean;
    simMode: 'singing' | 'speech' | 'feedback';
  }): ConsoleTelemetry {
    if (!params.enginePowerOn) {
      return {
        inputPeakDbfs: -96,
        outputPeakDbfs: -96,
        compGrDb: 0,
        deEsserGrDb: 0,
        shortLufs: -70,
        integratedLufs: -70,
        agcGainDb: 0,
        gateThresholdDb: -52,
        hpfHz: params.hpfHz,
        gateOpen: false,
        singingConfidence: 0,
        activeReverbMix: 0,
        activeDelayMix: 0,
        healthStatus: 'OPTIMAL - SUARA JERNIH',
        rawBands: new Array(64).fill(-84),
        procBands: new Array(64).fill(-84),
        eqCurve: new Array(64).fill(0),
        notchFreqs: [],
      };
    }

    this.simPhase += 0.065;
    const rawBands = new Array<number>(64);
    const procBands = new Array<number>(64);
    const eqCurve = new Array<number>(64);

    let liveBins: Uint8Array<ArrayBuffer> | null = null;
    if (this.isLiveMic && this.rawAnalyser) {
      liveBins = new Uint8Array(new ArrayBuffer(this.rawAnalyser.frequencyBinCount));
      this.rawAnalyser.getByteFrequencyData(liveBins);
    }

    let procBins: Uint8Array<ArrayBuffer> | null = null;
    if (this.getPlayingMask() !== 0 && this.procAnalyser) {
      procBins = new Uint8Array(new ArrayBuffer(this.procAnalyser.frequencyBinCount));
      this.procAnalyser.getByteFrequencyData(procBins);
    }

    const eqCenters = [110, 290, 650, 1800, 3200, 10500];
    const autoEqDb = params.autopilot
      ? [0.6, -3.1, -0.8, 0.9, 2.4, 1.9]
      : params.eqDb;

    const micTrimFactor = params.micTrimDb * 0.72;
    const bgmNorm = Math.max(0, Math.min(1.25, params.bgmGain)) / 1.25;
    const bgmDbOffset = bgmNorm <= 0.01 ? -40 : 20 * Math.log10(bgmNorm);
    const masterNorm = Math.max(0, Math.min(1.35, params.masterGain)) / 0.9;
    const masterDbOffset = masterNorm <= 0.01 ? -46 : 20 * Math.log10(masterNorm);

    const singingConf = params.simMode === 'singing' ? 0.88 : params.simMode === 'speech' ? 0.16 : 0.74;
    const revMix = !params.fxEqEnabled
      ? 0
      : params.autopilot
        ? (singingConf > 0.5 ? Math.max(params.reverbMix, 0.24) : 0.04)
        : params.reverbMix;

    const fxDensityBoost = params.fxEqEnabled ? revMix * 4.5 : 0;

    let maxInDb = -84;
    let maxOutDb = -84;

    for (let i = 0; i < 64; i++) {
      const freq = 20 * Math.pow(1000, i / 63);
      let eqVal = freq < params.hpfHz ? -12 * Math.log2(params.hpfHz / freq) : 0;
      if (params.fxEqEnabled) {
        for (let b = 0; b < 6; b++) {
          const oct = Math.log2(freq / eqCenters[b]);
          eqVal += autoEqDb[b] * Math.exp(-(oct * oct) / 0.45);
        }
      }
      if (params.karaokeVocalCut && freq >= 350 && freq <= 3400) {
        eqVal -= 7.5 * Math.exp(-Math.pow(Math.log2(freq / 1150), 2) / 0.9);
      }
      if (params.simMode === 'feedback' && Math.abs(freq - 1840) < 180) {
        eqVal -= 12 * Math.exp(-Math.pow((freq - 1840) / 70, 2));
      }
      eqCurve[i] = Math.max(-18, Math.min(12, eqVal));

      let rawDb = -78;
      if (liveBins) {
        const binIdx = Math.min(liveBins.length - 1, Math.floor((freq / 24000) * liveBins.length));
        rawDb = -84 + (liveBins[binIdx] / 255) * 76 + micTrimFactor * 0.45;
      } else {
        const f0 = params.simMode === 'singing' ? 220 : 145;
        const vocalBody = Math.exp(-Math.pow(Math.log2(freq / (f0 * 1.6)), 2) / 1.4) * 33;
        const mudBump = Math.exp(-Math.pow(Math.log2(freq / 290), 2) / 0.35) * 14;
        const shimmer = Math.sin(this.simPhase * 1.4 + i * 0.42) * 4.5 + Math.cos(this.simPhase * 0.7 + i * 0.2) * 3;
        const fbSpike = params.simMode === 'feedback' ? Math.exp(-Math.pow((freq - 1840) / 55, 2)) * 42 : 0;
        rawDb = -68 + vocalBody + mudBump + shimmer + fbSpike + micTrimFactor;
      }

      rawBands[i] = Math.max(-84, Math.min(0, rawDb));

      let bgmEnergyDb = -84;
      if (procBins) {
        const binIdx = Math.min(procBins.length - 1, Math.floor((freq / 24000) * procBins.length));
        bgmEnergyDb = -84 + (procBins[binIdx] / 255) * 76;
      } else if (params.karaokePlaying && bgmNorm > 0.02) {
        const bassHit = Math.exp(-Math.pow(Math.log2(freq / 78), 2) / 0.9) * (28 + 9 * Math.sin(this.simPhase * 2.4));
        const instrBed = Math.exp(-Math.pow(Math.log2(freq / 950), 2) / 2.8) * (24 + 5 * Math.cos(this.simPhase * 1.3 + i * 0.25));
        const vocalNotch = params.karaokeVocalCut ? -10 * Math.exp(-Math.pow(Math.log2(freq / 1250), 2) / 0.7) : 0;
        bgmEnergyDb = -52 + bassHit + instrBed + vocalNotch + bgmDbOffset;
      }

      const vocalProcessedDb = params.vocalMute ? -84 : rawBands[i] + eqCurve[i] * 0.85 + fxDensityBoost;
      const combinedPreMaster = Math.max(vocalProcessedDb, bgmEnergyDb);
      const procDb = combinedPreMaster + masterDbOffset;
      procBands[i] = Math.max(-84, Math.min(-0.3, procDb));

      if (rawBands[i] > maxInDb) maxInDb = rawBands[i];
      if (procBands[i] > maxOutDb) maxOutDb = procBands[i];
    }

    const activeOutputPresent = !params.vocalMute || params.karaokePlaying || this.getPlayingMask() !== 0;
    const effectiveShortLufs = activeOutputPresent
      ? Math.max(-70, Math.min(-4, -14.2 + Math.sin(this.simPhase * 0.5) * 0.6 + masterDbOffset * 0.75 + (params.karaokePlaying ? bgmNorm * 1.8 : 0) + (params.vocalMute ? bgmDbOffset * 0.4 : micTrimFactor * 0.25)))
      : -70;
    const effectiveIntegLufs = activeOutputPresent
      ? Math.max(-70, Math.min(-5, -14.0 + masterDbOffset * 0.72 + (params.karaokePlaying ? bgmNorm * 1.4 : 0)))
      : -70;

    return {
      inputPeakDbfs: params.vocalMute ? -84 : maxInDb,
      outputPeakDbfs: activeOutputPresent && masterNorm > 0.01 ? maxOutDb : -90,
      compGrDb: params.vocalMute ? 0 : -3.4 - Math.abs(Math.sin(this.simPhase)) * 2.1 - Math.max(0, params.micTrimDb * 0.22),
      deEsserGrDb: params.vocalMute ? 0 : -1.8 - Math.abs(Math.cos(this.simPhase * 1.7)) * 2.4,
      shortLufs: effectiveShortLufs,
      integratedLufs: effectiveIntegLufs,
      agcGainDb: params.autopilot ? 2.8 : 0,
      gateThresholdDb: -52,
      hpfHz: params.autopilot ? 92 : params.hpfHz,
      gateOpen: !params.vocalMute,
      singingConfidence: singingConf,
      activeReverbMix: revMix,
      activeDelayMix: !params.fxEqEnabled
        ? 0
        : params.autopilot
          ? (singingConf > 0.5 ? 0.11 : 0.01)
          : params.delayMix,
      healthStatus: params.simMode === 'feedback'
        ? 'FEEDBACK DITEKAN'
        : maxInDb > -1.5
          ? 'SINYAL TINGGI - TURUNKAN MIC'
          : 'OPTIMAL - SUARA JERNIH',
      rawBands,
      procBands,
      eqCurve,
      notchFreqs: params.simMode === 'feedback' ? [1840] : [],
    };
  }

  dispose() {
    this.micStream?.getTracks().forEach((t) => t.stop());
    this.ctx?.close();
    this.ctx = null;
  }
}
