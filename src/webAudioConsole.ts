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
  healthStatus: 'CRYSTAL CLEAR - OPTIMAL' | 'INPUT CLIPPING - LOWER SOUNDCARD MIC' | 'FEEDBACK SUPPRESSED';
  rawBands: number[];
  procBands: number[];
  eqCurve: number[];
  notchFreqs: number[];
}

export class WebConsoleAudioEngine {
  private ctx: AudioContext | null = null;
  private rawAnalyser: AnalyserNode | null = null;
  private procAnalyser: AnalyserNode | null = null;
  private masterGain: GainNode | null = null;
  private soundboardGain: GainNode | null = null;
  private micStream: MediaStream | null = null;
  private micSource: MediaStreamAudioSourceNode | null = null;
  private demoOsc: OscillatorNode | null = null;
  private demoGain: GainNode | null = null;
  private padBuffers: (AudioBuffer | null)[] = new Array(8).fill(null);
  private activePadSources: (AudioBufferSourceNode | null)[] = new Array(8).fill(null);
  private padLoopFlags: boolean[] = [false, false, false, false, false, true, false, false];
  private isLiveMic = false;
  private simPhase = 0;

  async ensureContext(): Promise<AudioContext> {
    if (!this.ctx) {
      this.ctx = new AudioContext({ sampleRate: 48000, latencyHint: 'interactive' });
      this.rawAnalyser = this.ctx.createAnalyser();
      this.rawAnalyser.fftSize = 1024;
      this.procAnalyser = this.ctx.createAnalyser();
      this.procAnalyser.fftSize = 1024;

      this.masterGain = this.ctx.createGain();
      this.masterGain.gain.value = 0.9;

      this.soundboardGain = this.ctx.createGain();
      this.soundboardGain.gain.value = 0.78;
      this.soundboardGain.connect(this.masterGain);
      this.masterGain.connect(this.procAnalyser);
      this.procAnalyser.connect(this.ctx.destination);

      this.generateDefaultPadBuffers();
    }
    if (this.ctx.state === 'suspended') {
      await this.ctx.resume();
    }
    return this.ctx;
  }

  async toggleLiveMic(): Promise<boolean> {
    const ctx = await this.ensureContext();
    if (this.isLiveMic) {
      this.micStream?.getTracks().forEach((t) => t.stop());
      this.micSource?.disconnect();
      this.micSource = null;
      this.micStream = null;
      this.isLiveMic = false;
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
    if (this.rawAnalyser) {
      this.micSource.connect(this.rawAnalyser);
    }
    this.isLiveMic = true;
    return true;
  }

  setMasterGain(gain: number) {
    if (this.masterGain && this.ctx) {
      this.masterGain.gain.setTargetAtTime(gain, this.ctx.currentTime, 0.02);
    }
  }

  setSoundboardGain(gain: number) {
    if (this.soundboardGain && this.ctx) {
      this.soundboardGain.gain.setTargetAtTime(gain, this.ctx.currentTime, 0.02);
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
        this.soundboardGain.gain.setValueAtTime(curGain || 0.78, this.ctx.currentTime);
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
        healthStatus: 'CRYSTAL CLEAR - OPTIMAL',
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

    const eqCenters = [110, 290, 650, 1800, 3200, 10500];
    const autoEqDb = params.autopilot
      ? [0.6, -3.1, -0.8, 0.9, 2.4, 1.9]
      : params.eqDb;

    let maxInDb = -74;
    let maxOutDb = -74;

    for (let i = 0; i < 64; i++) {
      const freq = 20 * Math.pow(1000, i / 63);
      // Compute smooth EQ curve (flat when FX/EQ bypassed)
      let eqVal = freq < params.hpfHz ? -12 * Math.log2(params.hpfHz / freq) : 0;
      if (params.fxEqEnabled) {
        for (let b = 0; b < 6; b++) {
          const oct = Math.log2(freq / eqCenters[b]);
          eqVal += autoEqDb[b] * Math.exp(-(oct * oct) / 0.45);
        }
      }
      if (params.simMode === 'feedback' && Math.abs(freq - 1840) < 180) {
        eqVal -= 12 * Math.exp(-Math.pow((freq - 1840) / 70, 2));
      }
      eqCurve[i] = Math.max(-18, Math.min(12, eqVal));

      let rawDb = -78;
      if (liveBins) {
        const binIdx = Math.min(liveBins.length - 1, Math.floor((freq / 24000) * liveBins.length));
        rawDb = -84 + (liveBins[binIdx] / 255) * 76;
      } else {
        // Synthesize realistic vocal harmonic contour
        const f0 = params.simMode === 'singing' ? 220 : 145;
        const vocalBody = Math.exp(-Math.pow(Math.log2(freq / (f0 * 1.6)), 2) / 1.4) * 34;
        const mudBump = Math.exp(-Math.pow(Math.log2(freq / 290), 2) / 0.35) * 14;
        const shimmer = Math.sin(this.simPhase * 1.4 + i * 0.42) * 4.5 + Math.cos(this.simPhase * 0.7 + i * 0.2) * 3;
        const fbSpike = params.simMode === 'feedback' ? Math.exp(-Math.pow((freq - 1840) / 55, 2)) * 42 : 0;
        rawDb = -68 + vocalBody + mudBump + shimmer + fbSpike;
      }

      rawBands[i] = Math.max(-84, Math.min(0, rawDb));
      const procDb = params.vocalMute ? -84 : rawBands[i] + eqCurve[i] * 0.85;
      procBands[i] = Math.max(-84, Math.min(-0.5, procDb));

      if (rawBands[i] > maxInDb) maxInDb = rawBands[i];
      if (procBands[i] > maxOutDb) maxOutDb = procBands[i];
    }

    const singingConf = params.simMode === 'singing' ? 0.88 : params.simMode === 'speech' ? 0.16 : 0.74;
    const revMix = !params.fxEqEnabled
      ? 0
      : params.autopilot
        ? (singingConf > 0.5 ? 0.28 : 0.025)
        : params.reverbMix;

    return {
      inputPeakDbfs: maxInDb,
      outputPeakDbfs: params.vocalMute ? -90 : maxOutDb,
      compGrDb: params.vocalMute ? 0 : -3.4 - Math.abs(Math.sin(this.simPhase)) * 2.1,
      deEsserGrDb: params.vocalMute ? 0 : -1.8 - Math.abs(Math.cos(this.simPhase * 1.7)) * 2.4,
      shortLufs: params.vocalMute ? -70 : -14.2 + Math.sin(this.simPhase * 0.5) * 0.6,
      integratedLufs: params.vocalMute ? -70 : -14.0,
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
        ? 'FEEDBACK SUPPRESSED'
        : maxInDb > -1.5
          ? 'INPUT CLIPPING - LOWER SOUNDCARD MIC'
          : 'CRYSTAL CLEAR - OPTIMAL',
      rawBands,
      procBands,
      eqCurve,
      notchFreqs: params.simMode === 'feedback' ? [1840] : [],
    };
  }

  dispose() {
    this.micStream?.getTracks().forEach((t) => t.stop());
    this.demoOsc?.stop();
    this.demoGain?.disconnect();
    this.ctx?.close();
    this.ctx = null;
  }
}
