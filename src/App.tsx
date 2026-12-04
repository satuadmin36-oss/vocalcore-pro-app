import React, { useEffect, useRef, useState } from 'react';
import {
  Check,
  Code2,
  Copy,
  FolderOpen,
  Lock,
  LockOpen,
  Mic,
  MicOff,
  Radio,
  Repeat,
  Sliders,
  Square,
  Usb,
  X,
} from 'lucide-react';
import { ANDROID_PROJECT_FILES, ProjectSourceFile } from './androidProjectManifest';
import { ConsoleTelemetry, WebConsoleAudioEngine } from './webAudioConsole';

interface PadItem {
  index: number;
  label: string;
  color: string;
  loop: boolean;
}

const INITIAL_PADS: PadItem[] = [
  { index: 0, label: 'AIRHORN', color: '#EF4444', loop: false },
  { index: 1, label: 'APPLAUSE', color: '#10B981', loop: false },
  { index: 2, label: 'RIMSHOT', color: '#F59E0B', loop: false },
  { index: 3, label: 'GIFT CHIME', color: '#06B6D4', loop: false },
  { index: 4, label: 'SUB DROP', color: '#8B5CF6', loop: false },
  { index: 5, label: 'TALK BGM', color: '#3B82F6', loop: true },
  { index: 6, label: 'COUNTDOWN', color: '#EC4899', loop: false },
  { index: 7, label: 'OUTRO PAD', color: '#14B8A6', loop: false },
];

interface ScenePreset {
  name: string;
  autopilot: boolean;
  doubler: boolean;
  hpfHz: number;
  reverbMix: number;
  delayMix: number;
  bpm: number;
  eqDb: number[];
}

const PRESETS: ScenePreset[] = [
  {
    name: 'Autopilot Studio Crystal',
    autopilot: true,
    doubler: true,
    hpfHz: 92,
    reverbMix: 0.26,
    delayMix: 0.11,
    bpm: 120,
    eqDb: [0.6, -3.1, -0.8, 0.9, 2.4, 1.9],
  },
  {
    name: 'Ballad Hall',
    autopilot: false,
    doubler: true,
    hpfHz: 85,
    reverbMix: 0.44,
    delayMix: 0.2,
    bpm: 78,
    eqDb: [2.0, -2.0, 0.0, 1.0, 2.0, 2.8],
  },
  {
    name: 'Pop/Dangdut Bright',
    autopilot: false,
    doubler: true,
    hpfHz: 98,
    reverbMix: 0.3,
    delayMix: 0.22,
    bpm: 132,
    eqDb: [-0.5, -3.5, 0.5, 1.6, 3.8, 3.5],
  },
  {
    name: 'Host Talk Dry',
    autopilot: false,
    doubler: false,
    hpfHz: 105,
    reverbMix: 0.02,
    delayMix: 0.0,
    bpm: 120,
    eqDb: [-1.5, -3.0, -1.0, 1.0, 2.8, 1.2],
  },
];

const EQ_BAND_LABELS = ['110Hz', '290Hz', '650Hz', '1.8kHz', '3.2kHz', '10.5kHz'];

export default function App() {
  const [activeTab, setActiveTab] = useState<'console' | 'source'>('console');
  const [autopilot, setAutopilot] = useState(true);
  const [vocalMute, setVocalMute] = useState(false);
  const [doubler, setDoubler] = useState(true);
  const [controlsLocked, setControlsLocked] = useState(false);
  const [liveMicActive, setLiveMicActive] = useState(false);
  const [simMode, setSimMode] = useState<'singing' | 'speech' | 'feedback'>('singing');
  const [activePresetName, setActivePresetName] = useState(PRESETS[0].name);
  const [eqDb, setEqDb] = useState<number[]>(PRESETS[0].eqDb);
  const [hpfHz, setHpfHz] = useState(92);
  const [reverbMix, setReverbMix] = useState(0.26);
  const [delayMix, setDelayMix] = useState(0.11);
  const [bpm, setBpm] = useState(120);
  const [masterGain, setMasterGain] = useState(0.9);
  const [sbMasterGain, setSbMasterGain] = useState(0.78);
  const [morphRatio, setMorphRatio] = useState(0);
  const [sceneA, setSceneA] = useState<ScenePreset>(PRESETS[0]);
  const [sceneB, setSceneB] = useState<ScenePreset>(PRESETS[1]);

  const [pads, setPads] = useState<PadItem[]>(INITIAL_PADS);
  const [playingMask, setPlayingMask] = useState(0);
  const [manualOpen, setManualOpen] = useState(false);

  const [isRecording, setIsRecording] = useState(false);
  const [recSeconds, setRecSeconds] = useState(0);
  const [recFormat, setRecFormat] = useState<'WAV' | 'M4A'>('WAV');

  const [actionFeed, setActionFeed] = useState<string[]>([
    'Auto-Gate locked at -52dB · HPF 92Hz',
    'Auto-EQ: Cut 290Hz -3.1dB · Boost 3.2kHz +2.4dB',
    'AGC Target Locked at -14.0 LUFS',
  ]);

  const [telemetry, setTelemetry] = useState<ConsoleTelemetry>({
    inputPeakDbfs: -18,
    outputPeakDbfs: -4.2,
    compGrDb: -3.4,
    deEsserGrDb: -1.9,
    shortLufs: -14.1,
    integratedLufs: -14.0,
    agcGainDb: 2.8,
    gateThresholdDb: -52,
    hpfHz: 92,
    gateOpen: true,
    singingConfidence: 0.88,
    activeReverbMix: 0.26,
    activeDelayMix: 0.11,
    healthStatus: 'CRYSTAL CLEAR - OPTIMAL',
    rawBands: new Array(64).fill(-65),
    procBands: new Array(64).fill(-65),
    eqCurve: new Array(64).fill(0),
    notchFreqs: [],
  });

  // Source inspector state
  const [selectedFile, setSelectedFile] = useState<ProjectSourceFile>(ANDROID_PROJECT_FILES[0]);
  const [fileFilter, setFileFilter] = useState<'ALL' | ProjectSourceFile['group']>('ALL');
  const [copiedPath, setCopiedPath] = useState<string | null>(null);

  const engineRef = useRef<WebConsoleAudioEngine | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const importTargetPadRef = useRef<number>(-1);
  const tapTimesRef = useRef<number[]>([]);

  useEffect(() => {
    const engine = new WebConsoleAudioEngine();
    engineRef.current = engine;
    return () => engine.dispose();
  }, []);

  useEffect(() => {
    if (!isRecording) return;
    const timer = window.setInterval(() => setRecSeconds((s) => s + 1), 1000);
    return () => window.clearInterval(timer);
  }, [isRecording]);

  // 60fps animation loop for FFT Spectrum + Broadcast Metering
  useEffect(() => {
    let raf = 0;
    const tick = () => {
      const engine = engineRef.current;
      if (engine) {
        const snap = engine.sampleTelemetry({
          autopilot,
          vocalMute,
          eqDb,
          hpfHz,
          reverbMix,
          delayMix,
          simMode,
        });
        setTelemetry(snap);
        setPlayingMask(engine.getPlayingMask());
        drawSpectrum(canvasRef.current, snap);
      }
      raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [autopilot, vocalMute, eqDb, hpfHz, reverbMix, delayMix, simMode]);

  const pushAction = (msg: string) => {
    setActionFeed((prev) => [msg, ...prev].slice(0, 8));
  };

  const handleToggleMic = async () => {
    if (!engineRef.current) return;
    try {
      const next = await engineRef.current.toggleLiveMic();
      setLiveMicActive(next);
      pushAction(next ? 'Live Browser Microphone Connected (48kHz)' : 'Switched to Studio Vocal Signal Simulator');
    } catch {
      pushAction('Microphone permission denied; using signal simulator');
    }
  };

  const handleApplyPreset = (preset: ScenePreset) => {
    if (controlsLocked) return;
    setActivePresetName(preset.name);
    setAutopilot(preset.autopilot);
    setDoubler(preset.doubler);
    setHpfHz(preset.hpfHz);
    setReverbMix(preset.reverbMix);
    setDelayMix(preset.delayMix);
    setBpm(preset.bpm);
    setEqDb(preset.eqDb);
    pushAction(`Preset Loaded: ${preset.name}`);
  };

  const handleMorphChange = (t: number) => {
    if (controlsLocked) return;
    setMorphRatio(t);
    const lerp = (x: number, y: number) => x + (y - x) * t;
    setAutopilot(t < 0.05 ? sceneA.autopilot : t > 0.95 ? sceneB.autopilot : false);
    setHpfHz(Math.round(lerp(sceneA.hpfHz, sceneB.hpfHz)));
    setReverbMix(lerp(sceneA.reverbMix, sceneB.reverbMix));
    setDelayMix(lerp(sceneA.delayMix, sceneB.delayMix));
    setEqDb(sceneA.eqDb.map((v, i) => lerp(v, sceneB.eqDb[i])));
  };

  const handleTapTempo = () => {
    if (controlsLocked) return;
    const now = performance.now();
    const list = tapTimesRef.current;
    if (list.length > 0 && now - list[list.length - 1] > 2200) list.length = 0;
    list.push(now);
    if (list.length > 5) list.shift();
    if (list.length >= 2) {
      let sum = 0;
      for (let i = 1; i < list.length; i++) sum += list[i] - list[i - 1];
      const nextBpm = Math.max(60, Math.min(200, Math.round(60000 / (sum / (list.length - 1)))));
      setBpm(nextBpm);
      pushAction(`Tap Tempo Locked: ${nextBpm} BPM`);
    }
  };

  const handleTriggerPad = async (idx: number) => {
    if (controlsLocked || !engineRef.current) return;
    await engineRef.current.triggerPad(idx);
    setPlayingMask(engineRef.current.getPlayingMask());
  };

  const handleTogglePadLoop = (idx: number) => {
    if (controlsLocked) return;
    setPads((prev) =>
      prev.map((p) => {
        if (p.index !== idx) return p;
        const nextLoop = !p.loop;
        engineRef.current?.setPadLoop(idx, nextLoop);
        return { ...p, loop: nextLoop };
      })
    );
  };

  const handleImportPadClick = (idx: number) => {
    if (controlsLocked) return;
    importTargetPadRef.current = idx;
    fileInputRef.current?.click();
  };

  const handleFileChosen = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    const idx = importTargetPadRef.current;
    e.target.value = '';
    if (!file || idx < 0 || !engineRef.current) return;
    try {
      await engineRef.current.importPadFile(idx, file);
      const label = file.name.replace(/\.[^.]+$/, '').toUpperCase().slice(0, 12);
      setPads((prev) => prev.map((p) => (p.index === idx ? { ...p, label } : p)));
      pushAction(`Pad ${idx + 1} Imported: ${file.name}`);
    } catch {
      pushAction('Failed to decode audio file');
    }
  };

  const handleCopyFile = async (file: ProjectSourceFile) => {
    await navigator.clipboard.writeText(file.content);
    setCopiedPath(file.path);
    window.setTimeout(() => setCopiedPath(null), 1500);
  };

  const filteredSourceFiles =
    fileFilter === 'ALL'
      ? ANDROID_PROJECT_FILES
      : ANDROID_PROJECT_FILES.filter((f) => f.group === fileFilter);

  const healthBadgeClass =
    telemetry.healthStatus === 'CRYSTAL CLEAR - OPTIMAL'
      ? 'border-emerald-500/50 bg-emerald-500/15 text-emerald-400'
      : telemetry.healthStatus === 'FEEDBACK SUPPRESSED'
        ? 'border-amber-500/50 bg-amber-500/15 text-amber-300'
        : 'border-rose-500/50 bg-rose-500/15 text-rose-400';

  return (
    <div className="min-h-screen bg-[#07090D] text-slate-100 flex flex-col">
      <input
        ref={fileInputRef}
        type="file"
        accept="audio/*"
        className="hidden"
        onChange={handleFileChosen}
      />

      {/* Top Navigation / Mode Switch Bar */}
      <header className="h-14 border-b border-[#1E2634] bg-[#0B0E15] px-5 flex items-center justify-between gap-8 shrink-0">
        <div className="text-base font-extrabold tracking-tight text-slate-100 whitespace-nowrap shrink-0">
          VocalCore Pro Console
        </div>

        <nav className="flex items-center gap-6 text-sm font-medium">
          <button
            onClick={() => setActiveTab('console')}
            className={`whitespace-nowrap shrink-0 pb-1 border-b-2 transition-colors ${
              activeTab === 'console'
                ? 'border-cyan-400 text-cyan-300'
                : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
          >
            Landscape Console Preview
          </button>
          <button
            onClick={() => setActiveTab('source')}
            className={`whitespace-nowrap shrink-0 pb-1 border-b-2 transition-colors flex items-center gap-1.5 ${
              activeTab === 'source'
                ? 'border-cyan-400 text-cyan-300'
                : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
          >
            <Code2 className="w-4 h-4" />
            <span>Android Kotlin & C++ Oboe Project ({ANDROID_PROJECT_FILES.length} files)</span>
          </button>
        </nav>

        <div className="flex items-center gap-3 shrink-0">
          <button
            onClick={handleToggleMic}
            className={`px-3.5 py-1.5 rounded-md text-xs font-semibold whitespace-nowrap shrink-0 border transition-colors flex items-center gap-1.5 ${
              liveMicActive
                ? 'bg-emerald-500/20 border-emerald-500/60 text-emerald-300'
                : 'bg-[#151B26] border-[#253042] text-slate-200 hover:border-cyan-500/50'
            }`}
          >
            <Mic className="w-3.5 h-3.5" />
            <span>{liveMicActive ? 'Live Mic Active' : 'Use Live Mic'}</span>
          </button>
        </div>
      </header>

      {activeTab === 'console' ? (
        <main className="flex-1 p-3 md:p-4 max-w-[1440px] w-full mx-auto flex flex-col gap-2.5">
          {/* 1. Hardware Telemetry Top Bar */}
          <section className="bg-[#10141D] border border-[#232C3C] rounded-lg px-3.5 py-2 flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-3">
              <div className="flex items-center gap-1.5 px-2.5 py-1 rounded bg-emerald-500/15 border border-emerald-500/40 text-emerald-400 text-xs font-mono font-semibold whitespace-nowrap">
                <Usb className="w-3.5 h-3.5" />
                <span>USB OTG: Soundcard Exclusive</span>
              </div>
              <div className="hidden lg:flex items-center gap-4 text-xs font-mono">
                <span className="text-slate-400">LATENCY <strong className="text-cyan-300">4.2ms</strong></span>
                <span className="text-slate-400">RATE <strong className="text-slate-100">48kHz</strong></span>
                <span className="text-slate-400">BUF <strong className="text-slate-100">96f</strong></span>
                <span className="text-slate-400">CPU DSP <strong className="text-emerald-400">7.4%</strong></span>
                <span className="text-slate-400">TEMP <strong className="text-slate-200">33.2°C</strong></span>
              </div>
            </div>

            <div className="flex items-center gap-2">
              <div className="flex items-center bg-[#090C11] border border-[#1E2634] rounded-md p-0.5 text-[11px] font-mono">
                <button
                  onClick={() => { setSimMode('singing'); pushAction('Singing Detected (88%): Studio Reverb Engaged'); }}
                  className={`px-2 py-1 rounded transition-colors ${simMode === 'singing' ? 'bg-cyan-500/20 text-cyan-300' : 'text-slate-400'}`}
                >
                  Sim: Singing
                </button>
                <button
                  onClick={() => { setSimMode('speech'); pushAction('Speech Detected: Reverb Ducked 90% (Auto-Dry)'); }}
                  className={`px-2 py-1 rounded transition-colors ${simMode === 'speech' ? 'bg-emerald-500/20 text-emerald-300' : 'text-slate-400'}`}
                >
                  Sim: Speech
                </button>
                <button
                  onClick={() => { setSimMode('feedback'); pushAction('Feedback 1840Hz Notch -12dB (<15ms)'); }}
                  className={`px-2 py-1 rounded transition-colors ${simMode === 'feedback' ? 'bg-amber-500/20 text-amber-300' : 'text-slate-400'}`}
                >
                  Sim: Feedback
                </button>
              </div>

              <button
                onClick={() => {
                  if (controlsLocked) return;
                  const next = !autopilot;
                  setAutopilot(next);
                  pushAction(next ? 'AUTOPILOT: ACTIVE' : 'Manual Override Active');
                }}
                disabled={controlsLocked}
                className={`px-3 py-1.5 rounded-md text-xs font-bold whitespace-nowrap transition-colors ${
                  autopilot
                    ? 'bg-emerald-500/20 border border-emerald-500/50 text-emerald-300'
                    : 'bg-amber-500/20 border border-amber-500/50 text-amber-300'
                }`}
              >
                {autopilot ? 'AUTOPILOT: ACTIVE' : 'MANUAL OVERRIDE'}
              </button>

              <button
                onClick={() => setManualOpen(true)}
                disabled={controlsLocked}
                className="px-2.5 py-1.5 rounded-md bg-[#161C27] border border-[#263144] text-xs font-semibold text-slate-200 hover:border-cyan-500/50 flex items-center gap-1 whitespace-nowrap"
              >
                <Sliders className="w-3.5 h-3.5 text-cyan-400" />
                <span>Tweak</span>
              </button>

              <button
                onClick={() => setControlsLocked((v) => !v)}
                className={`px-2.5 py-1.5 rounded-md text-xs font-bold flex items-center gap-1 whitespace-nowrap ${
                  controlsLocked
                    ? 'bg-rose-600 text-white'
                    : 'bg-[#161C27] border border-[#263144] text-slate-300'
                }`}
              >
                {controlsLocked ? <Lock className="w-3.5 h-3.5" /> : <LockOpen className="w-3.5 h-3.5" />}
                <span>{controlsLocked ? 'LOCKED' : 'LOCK'}</span>
              </button>
            </div>
          </section>

          {/* 2. Live Health Banner & Action Ticker */}
          <section className="bg-[#10141D] border border-[#232C3C] rounded-lg px-3.5 py-1.5 flex items-center gap-3 overflow-hidden">
            <span className={`px-2.5 py-0.5 rounded border text-[11px] font-mono font-bold whitespace-nowrap shrink-0 ${healthBadgeClass}`}>
              {telemetry.healthStatus}
            </span>
            <div className="flex items-center gap-4 overflow-x-auto text-xs font-mono text-slate-400 whitespace-nowrap">
              {actionFeed.map((item, idx) => (
                <span key={idx} className={idx === 0 ? 'text-slate-200' : 'text-slate-500'}>
                  {item}
                </span>
              ))}
            </div>
          </section>

          {/* 3. Main Landscape Hardware Console Grid */}
          <section className="flex-1 grid grid-cols-1 lg:grid-cols-12 gap-2.5 min-h-[480px]">
            {/* Left 6 cols: 60fps Dual FFT + A/B Scene Morph */}
            <div className="lg:col-span-6 flex flex-col gap-2.5">
              <div className="flex-1 bg-[#10141D] border border-[#232C3C] rounded-lg p-3 flex flex-col">
                <div className="flex flex-wrap items-center justify-between gap-2 mb-2">
                  <div className="flex items-center gap-3 text-xs">
                    <span className="font-bold text-slate-100 tracking-wide">DUAL FFT 20Hz–20kHz</span>
                    <span className="text-slate-400 font-mono">Raw Mic</span>
                    <span className="text-cyan-300 font-mono">Processed</span>
                    <span className="text-amber-400 font-mono">6-Band EQ</span>
                  </div>
                  <div className="flex items-center gap-3 text-[11px] font-mono">
                    <span className="text-emerald-400">
                      GATE {telemetry.gateThresholdDb}dB · HPF {telemetry.hpfHz}Hz
                    </span>
                    <span className={telemetry.singingConfidence >= 0.5 ? 'text-cyan-300 font-bold' : 'text-emerald-300 font-bold'}>
                      {telemetry.singingConfidence >= 0.5
                        ? `SINGING · REVERB ${Math.round(telemetry.activeReverbMix * 100)}%`
                        : 'HOST SPEECH · AUTO-DRY 90%'}
                    </span>
                  </div>
                </div>

                <div className="flex-1 bg-[#07090D] border border-[#1B2230] rounded-md relative min-h-[260px]">
                  <canvas ref={canvasRef} width={760} height={300} className="w-full h-full block rounded-md" />
                </div>
              </div>

              {/* A/B Instant Scene Morph & Presets */}
              <div className="bg-[#10141D] border border-[#232C3C] rounded-lg p-3 flex flex-col gap-2.5">
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-1.5">
                  {PRESETS.map((preset) => (
                    <button
                      key={preset.name}
                      onClick={() => handleApplyPreset(preset)}
                      disabled={controlsLocked}
                      className={`px-2 py-1.5 rounded text-[11px] font-bold truncate transition-colors ${
                        activePresetName === preset.name
                          ? 'bg-cyan-500 text-slate-950'
                          : 'bg-[#161C27] text-slate-300 hover:bg-[#1E2634]'
                      }`}
                    >
                      {preset.name}
                    </button>
                  ))}
                </div>
                <div className="flex items-center gap-2.5">
                  <button
                    onClick={() => {
                      if (controlsLocked) return;
                      setSceneA({ name: activePresetName, autopilot, doubler, hpfHz, reverbMix, delayMix, bpm, eqDb });
                      setMorphRatio(0);
                      pushAction('Saved Current State to Scene A');
                    }}
                    disabled={controlsLocked}
                    className="px-2.5 py-1 rounded bg-[#161C27] border border-[#263144] text-[11px] font-mono font-bold text-cyan-300 whitespace-nowrap"
                  >
                    SET A
                  </button>
                  <input
                    type="range"
                    min={0}
                    max={1}
                    step={0.01}
                    value={morphRatio}
                    disabled={controlsLocked}
                    onChange={(e) => handleMorphChange(parseFloat(e.target.value))}
                    className="flex-1"
                  />
                  <button
                    onClick={() => {
                      if (controlsLocked) return;
                      setSceneB({ name: activePresetName, autopilot, doubler, hpfHz, reverbMix, delayMix, bpm, eqDb });
                      setMorphRatio(1);
                      pushAction('Saved Current State to Scene B');
                    }}
                    disabled={controlsLocked}
                    className="px-2.5 py-1 rounded bg-[#161C27] border border-[#263144] text-[11px] font-mono font-bold text-amber-300 whitespace-nowrap"
                  >
                    SET B
                  </button>
                </div>
              </div>
            </div>

            {/* Center 2 cols: Broadcast Metering */}
            <div className="lg:col-span-2 bg-[#10141D] border border-[#232C3C] rounded-lg p-3 flex flex-col justify-between gap-3">
              <div className="text-xs font-bold text-slate-100 tracking-wide">BROADCAST METERS</div>

              <div className="flex-1 grid grid-cols-4 gap-2 min-h-[220px]">
                <VerticalMeter
                  label="IN"
                  value={telemetry.inputPeakDbfs.toFixed(0)}
                  pct={((telemetry.inputPeakDbfs + 60) / 60) * 100}
                  color={telemetry.inputPeakDbfs > -1.5 ? '#EF4444' : '#06B6D4'}
                />
                <VerticalMeter
                  label="OUT"
                  value={telemetry.outputPeakDbfs.toFixed(0)}
                  pct={((telemetry.outputPeakDbfs + 60) / 60) * 100}
                  color={telemetry.outputPeakDbfs > -0.6 ? '#F59E0B' : '#10B981'}
                />
                <VerticalMeter
                  label="GR"
                  value={telemetry.compGrDb.toFixed(0)}
                  pct={(Math.abs(telemetry.compGrDb) / 18) * 100}
                  color="#F59E0B"
                  topDown
                />
                <LufsMeterBar shortLufs={telemetry.shortLufs} integLufs={telemetry.integratedLufs} />
              </div>

              <div className="bg-[#07090D] border border-[#1B2230] rounded-md p-2 text-[11px] font-mono space-y-1">
                <div className="flex justify-between"><span className="text-slate-500">SHORT LUFS</span><span className="text-cyan-300 font-bold">{telemetry.shortLufs.toFixed(1)}</span></div>
                <div className="flex justify-between"><span className="text-slate-500">INTEG LUFS</span><span className="text-emerald-400 font-bold">{telemetry.integratedLufs.toFixed(1)}</span></div>
                <div className="flex justify-between"><span className="text-slate-500">DE-ESSER</span><span className="text-amber-300">{telemetry.deEsserGrDb.toFixed(1)}dB</span></div>
                <div className="flex justify-between"><span className="text-slate-500">AGC GAIN</span><span className="text-slate-300">+{telemetry.agcGainDb.toFixed(1)}dB</span></div>
              </div>
            </div>

            {/* Right 4 cols: 8-Pad Soundboard + Master & Recorder */}
            <div className="lg:col-span-4 flex flex-col gap-2.5">
              {/* Soundboard */}
              <div className="flex-1 bg-[#10141D] border border-[#232C3C] rounded-lg p-3 flex flex-col gap-2.5">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-bold text-slate-100">8-PAD SOUNDBOARD</span>
                  <div className="flex items-center gap-2">
                    <span className="text-[11px] font-mono text-slate-400">BGM {Math.round(sbMasterGain * 100)}%</span>
                    <input
                      type="range"
                      min={0}
                      max={1.25}
                      step={0.01}
                      value={sbMasterGain}
                      disabled={controlsLocked}
                      onChange={(e) => {
                        const v = parseFloat(e.target.value);
                        setSbMasterGain(v);
                        engineRef.current?.setSoundboardGain(v);
                      }}
                      className="w-20"
                    />
                    <button
                      onClick={() => engineRef.current?.fadeOutAllPads()}
                      disabled={controlsLocked}
                      className="px-2 py-1 rounded bg-[#28191D] border border-amber-500/30 text-[10px] font-bold text-amber-300 whitespace-nowrap"
                    >
                      FADE OUT
                    </button>
                  </div>
                </div>

                <div className="flex-1 grid grid-cols-2 sm:grid-cols-4 gap-2">
                  {pads.map((pad) => {
                    const active = (playingMask & (1 << pad.index)) !== 0;
                    return (
                      <div
                        key={pad.index}
                        onClick={() => handleTriggerPad(pad.index)}
                        role="button"
                        tabIndex={0}
                        onKeyDown={(e) => { if (e.key === 'Enter' || e.key === ' ') handleTriggerPad(pad.index); }}
                        style={{
                          borderColor: active ? pad.color : `${pad.color}66`,
                          backgroundColor: active ? `${pad.color}38` : '#161C27',
                        }}
                        className="rounded-lg border p-2 flex flex-col justify-between cursor-pointer select-none min-h-[76px] transition-transform active:scale-[0.98]"
                      >
                        <div className="flex items-center justify-between">
                          <span style={{ color: pad.color }} className="text-[10px] font-mono font-bold">
                            P{pad.index + 1}
                          </span>
                          <div className="flex items-center gap-1">
                            <button
                              type="button"
                              onClick={(e) => { e.stopPropagation(); handleTogglePadLoop(pad.index); }}
                              title="Toggle Loop"
                              className={`p-0.5 rounded ${pad.loop ? 'text-cyan-300' : 'text-slate-500 hover:text-slate-300'}`}
                            >
                              <Repeat className="w-3 h-3" />
                            </button>
                            <button
                              type="button"
                              onClick={(e) => { e.stopPropagation(); handleImportPadClick(pad.index); }}
                              title="Import MP3/WAV"
                              className="p-0.5 rounded text-slate-500 hover:text-slate-200"
                            >
                              <FolderOpen className="w-3 h-3" />
                            </button>
                          </div>
                        </div>
                        <div className="text-xs font-bold text-slate-100 truncate">{pad.label}</div>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Master + Session Recorder */}
              <div className="bg-[#10141D] border border-[#232C3C] rounded-lg p-3 flex items-stretch gap-3">
                <div className="flex-1 flex flex-col justify-between gap-2">
                  <div className="flex items-center justify-between text-xs font-mono">
                    <span className="font-bold text-slate-200">MASTER {Math.round(masterGain * 100)}%</span>
                    <span className="text-cyan-300">{bpm} BPM</span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={1.35}
                    step={0.01}
                    value={masterGain}
                    disabled={controlsLocked}
                    onChange={(e) => {
                      const v = parseFloat(e.target.value);
                      setMasterGain(v);
                      engineRef.current?.setMasterGain(v);
                    }}
                  />
                  <div className="grid grid-cols-2 gap-1.5">
                    <button
                      onClick={() => !controlsLocked && setDoubler((v) => !v)}
                      disabled={controlsLocked}
                      className={`py-1.5 rounded text-[11px] font-bold ${
                        doubler ? 'bg-violet-600 text-white' : 'bg-[#161C27] text-slate-300'
                      }`}
                    >
                      DOUBLER
                    </button>
                    <button
                      onClick={handleTapTempo}
                      disabled={controlsLocked}
                      className="py-1.5 rounded bg-[#161C27] border border-[#263144] text-[11px] font-bold text-cyan-300"
                    >
                      TAP TEMPO
                    </button>
                  </div>
                </div>

                {/* Recorder */}
                <div className="w-32 flex flex-col justify-between gap-1.5">
                  <div className="flex items-center justify-between text-[11px] font-mono">
                    <button
                      onClick={() => !isRecording && setRecFormat((f) => (f === 'WAV' ? 'M4A' : 'WAV'))}
                      className="text-slate-400 hover:text-slate-200"
                    >
                      {recFormat === 'WAV' ? '24b WAV' : 'AAC M4A'}
                    </button>
                    <span className={isRecording ? 'text-rose-400 font-bold' : 'text-slate-300'}>
                      {String(Math.floor(recSeconds / 60)).padStart(2, '0')}:{String(recSeconds % 60).padStart(2, '0')}
                    </span>
                  </div>
                  <button
                    onClick={() => {
                      if (controlsLocked) return;
                      if (isRecording) {
                        setIsRecording(false);
                        pushAction(`Session Saved (${recFormat} 48kHz)`);
                      } else {
                        setRecSeconds(0);
                        setIsRecording(true);
                        pushAction(`Recording Started (${recFormat} 48kHz)`);
                      }
                    }}
                    disabled={controlsLocked}
                    className={`flex-1 rounded-md text-xs font-bold flex items-center justify-center gap-1.5 ${
                      isRecording ? 'bg-rose-600 text-white' : 'bg-[#231318] border border-rose-500/40 text-rose-300'
                    }`}
                  >
                    {isRecording ? <Square className="w-3.5 h-3.5 fill-current" /> : <Radio className="w-3.5 h-3.5" />}
                    <span>{isRecording ? 'STOP' : 'REC'}</span>
                  </button>
                </div>

                {/* Vocal Mute */}
                <button
                  onClick={() => {
                    if (controlsLocked) return;
                    const next = !vocalMute;
                    setVocalMute(next);
                    pushAction(next ? 'Vocal Channel MUTED' : 'Vocal Channel LIVE');
                  }}
                  disabled={controlsLocked}
                  className={`w-20 rounded-lg flex flex-col items-center justify-center gap-1 text-[11px] font-extrabold transition-colors ${
                    vocalMute
                      ? 'bg-rose-600 text-white'
                      : 'bg-[#1A2230] border border-rose-500/40 text-rose-400 hover:bg-rose-500/15'
                  }`}
                >
                  <MicOff className="w-5 h-5" />
                  <span>{vocalMute ? 'MUTED' : 'MUTE'}</span>
                </button>
              </div>
            </div>
          </section>
        </main>
      ) : (
        /* Android Project Source Inspector */
        <main className="flex-1 max-w-[1440px] w-full mx-auto p-4 grid grid-cols-1 lg:grid-cols-12 gap-4 min-h-[600px]">
          <aside className="lg:col-span-4 bg-[#10141D] border border-[#232C3C] rounded-lg p-3 flex flex-col gap-3 max-h-[80vh]">
            <div className="flex flex-wrap gap-1.5">
              {(['ALL', 'Build & CI', 'C++ Oboe DSP', 'Kotlin Audio Engine', 'Jetpack Compose UI'] as const).map((g) => (
                <button
                  key={g}
                  onClick={() => setFileFilter(g)}
                  className={`px-2.5 py-1 rounded text-xs font-medium whitespace-nowrap ${
                    fileFilter === g ? 'bg-cyan-500 text-slate-950 font-bold' : 'bg-[#161C27] text-slate-300'
                  }`}
                >
                  {g}
                </button>
              ))}
            </div>
            <div className="flex-1 overflow-y-auto space-y-1 pr-1">
              {filteredSourceFiles.map((file) => (
                <button
                  key={file.path}
                  onClick={() => setSelectedFile(file)}
                  className={`w-full text-left px-3 py-2 rounded-md text-xs font-mono transition-colors ${
                    selectedFile.path === file.path
                      ? 'bg-cyan-500/15 border border-cyan-500/50 text-cyan-300'
                      : 'bg-[#0B0E15] border border-transparent text-slate-300 hover:bg-[#161C27]'
                  }`}
                >
                  <div className="truncate font-semibold">{file.path.split('/').pop()}</div>
                  <div className="truncate text-[10px] text-slate-500">{file.path}</div>
                </button>
              ))}
            </div>
          </aside>

          <section className="lg:col-span-8 bg-[#10141D] border border-[#232C3C] rounded-lg flex flex-col max-h-[80vh] overflow-hidden">
            <div className="px-4 py-2.5 border-b border-[#232C3C] flex items-center justify-between gap-4">
              <span className="font-mono text-xs text-cyan-300 truncate">{selectedFile.path}</span>
              <button
                onClick={() => handleCopyFile(selectedFile)}
                className="px-3 py-1 rounded bg-[#161C27] border border-[#263144] text-xs font-medium text-slate-200 flex items-center gap-1.5 whitespace-nowrap shrink-0"
              >
                {copiedPath === selectedFile.path ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                <span>{copiedPath === selectedFile.path ? 'Copied' : 'Copy File'}</span>
              </button>
            </div>
            <pre className="flex-1 overflow-auto p-4 text-xs font-mono text-slate-200 leading-relaxed bg-[#07090D]">
              {selectedFile.content}
            </pre>
          </section>
        </main>
      )}

      {/* Manual Override Modal */}
      {manualOpen && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="bg-[#10141D] border border-[#263144] rounded-xl max-w-2xl w-full p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-bold text-slate-100">Manual DSP Override Drawer</h2>
              <button onClick={() => setManualOpen(false)} className="text-slate-400 hover:text-white">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
              <div className="space-y-3">
                <label className="block">
                  <div className="flex justify-between mb-1 font-mono">
                    <span className="text-slate-400">HPF Cutoff</span>
                    <span className="text-cyan-300">{hpfHz} Hz</span>
                  </div>
                  <input
                    type="range"
                    min={60}
                    max={140}
                    value={hpfHz}
                    onChange={(e) => { setAutopilot(false); setHpfHz(Number(e.target.value)); }}
                    className="w-full"
                  />
                </label>
                <label className="block">
                  <div className="flex justify-between mb-1 font-mono">
                    <span className="text-slate-400">Reverb Mix</span>
                    <span className="text-cyan-300">{Math.round(reverbMix * 100)}%</span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={0.75}
                    step={0.01}
                    value={reverbMix}
                    onChange={(e) => { setAutopilot(false); setReverbMix(Number(e.target.value)); }}
                    className="w-full"
                  />
                </label>
                <label className="block">
                  <div className="flex justify-between mb-1 font-mono">
                    <span className="text-slate-400">Tempo Delay Mix</span>
                    <span className="text-cyan-300">{Math.round(delayMix * 100)}%</span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={0.55}
                    step={0.01}
                    value={delayMix}
                    onChange={(e) => { setAutopilot(false); setDelayMix(Number(e.target.value)); }}
                    className="w-full"
                  />
                </label>
              </div>

              <div className="space-y-2">
                {EQ_BAND_LABELS.map((lbl, idx) => (
                  <label key={lbl} className="block">
                    <div className="flex justify-between font-mono text-[11px]">
                      <span className="text-slate-400">EQ {lbl}</span>
                      <span className="text-amber-300">{eqDb[idx] >= 0 ? `+${eqDb[idx].toFixed(1)}` : eqDb[idx].toFixed(1)} dB</span>
                    </div>
                    <input
                      type="range"
                      min={-10}
                      max={10}
                      step={0.1}
                      value={eqDb[idx]}
                      onChange={(e) => {
                        const v = Number(e.target.value);
                        setAutopilot(false);
                        setEqDb((prev) => prev.map((x, i) => (i === idx ? v : x)));
                      }}
                      className="w-full"
                    />
                  </label>
                ))}
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function VerticalMeter({
  label,
  value,
  pct,
  color,
  topDown = false,
}: {
  label: string;
  value: string;
  pct: number;
  color: string;
  topDown?: boolean;
}) {
  const clamped = Math.max(0, Math.min(100, pct));
  return (
    <div className="flex flex-col items-center gap-1.5 h-full">
      <span className="text-[10px] font-mono font-bold text-slate-400">{label}</span>
      <div className="flex-1 w-3.5 bg-[#07090D] rounded relative overflow-hidden border border-[#1B2230]">
        <div
          style={{
            height: `${clamped}%`,
            backgroundColor: color,
            top: topDown ? 0 : undefined,
            bottom: topDown ? undefined : 0,
          }}
          className="absolute left-0 right-0 rounded transition-all duration-75"
        />
      </div>
      <span className="text-[10px] font-mono text-slate-200">{value}</span>
    </div>
  );
}

function LufsMeterBar({ shortLufs, integLufs }: { shortLufs: number; integLufs: number }) {
  const pct = Math.max(0, Math.min(100, ((shortLufs + 42) / 42) * 100));
  const targetPct = ((-14 + 42) / 42) * 100;
  return (
    <div className="flex flex-col items-center gap-1.5 h-full">
      <span className="text-[10px] font-mono font-bold text-cyan-300">LUFS</span>
      <div className="flex-1 w-4 bg-[#07090D] rounded relative overflow-hidden border border-[#1B2230]">
        <div
          style={{ bottom: `${((-16 + 42) / 42) * 100}%`, height: `${(4 / 42) * 100}%` }}
          className="absolute left-0 right-0 bg-emerald-500/25"
        />
        <div
          style={{ height: `${pct}%`, bottom: 0 }}
          className="absolute left-0.5 right-0.5 bg-emerald-400 rounded transition-all duration-75"
        />
        <div style={{ bottom: `${targetPct}%` }} className="absolute left-0 right-0 h-0.5 bg-white" />
      </div>
      <span className="text-[10px] font-mono font-bold text-emerald-400">{integLufs.toFixed(0)}</span>
    </div>
  );
}

function drawSpectrum(canvas: HTMLCanvasElement | null, snap: ConsoleTelemetry) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  const w = canvas.width;
  const h = canvas.height;
  ctx.clearRect(0, 0, w, h);

  const minDb = -84;
  const maxDb = 6;
  const dbToY = (db: number) => h * (1 - Math.max(0, Math.min(1, (db - minDb) / (maxDb - minDb))));

  // Grid lines
  ctx.strokeStyle = '#161D2B';
  ctx.lineWidth = 1;
  [-72, -48, -24, 0].forEach((db) => {
    const y = dbToY(db);
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
    ctx.stroke();
  });

  const n = snap.rawBands.length;
  const stepX = w / (n - 1);

  // Raw Mic Spectrum (dashed)
  ctx.save();
  ctx.setLineDash([5, 4]);
  ctx.strokeStyle = '#64748B';
  ctx.lineWidth = 1.6;
  ctx.beginPath();
  for (let i = 0; i < n; i++) {
    const x = i * stepX;
    const y = dbToY(snap.rawBands[i]);
    if (i === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.stroke();
  ctx.restore();

  // Processed Output Fill + Line
  const grad = ctx.createLinearGradient(0, 0, 0, h);
  grad.addColorStop(0, 'rgba(34, 211, 238, 0.28)');
  grad.addColorStop(1, 'rgba(6, 182, 212, 0.02)');

  ctx.beginPath();
  ctx.moveTo(0, h);
  for (let i = 0; i < n; i++) {
    ctx.lineTo(i * stepX, dbToY(snap.procBands[i]));
  }
  ctx.lineTo(w, h);
  ctx.closePath();
  ctx.fillStyle = grad;
  ctx.fill();

  ctx.strokeStyle = '#22D3EE';
  ctx.lineWidth = 2.2;
  ctx.beginPath();
  for (let i = 0; i < n; i++) {
    const x = i * stepX;
    const y = dbToY(snap.procBands[i]);
    if (i === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.stroke();

  // 6-Band EQ Curve
  const eqZero = h * 0.42;
  ctx.strokeStyle = '#F59E0B';
  ctx.lineWidth = 2;
  ctx.beginPath();
  for (let i = 0; i < n; i++) {
    const x = i * stepX;
    const y = Math.max(6, Math.min(h - 6, eqZero - snap.eqCurve[i] * (h * 0.016)));
    if (i === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.stroke();

  // Anti-feedback notch markers
  snap.notchFreqs.forEach((f) => {
    const nx = (Math.log10(f / 20) / Math.log10(1000)) * w;
    ctx.strokeStyle = '#EF4444';
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.moveTo(nx, 0);
    ctx.lineTo(nx, h);
    ctx.stroke();
  });
}
