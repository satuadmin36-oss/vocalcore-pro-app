import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Bluetooth,
  BluetoothConnected,
  BluetoothOff,
  Camera,
  Check,
  Code2,
  Copy,
  Download,
  ExternalLink,
  Headphones,
  HelpCircle,
  Maximize2,
  Mic,
  MicOff,
  Music,
  Pause,
  Pencil,
  Play,
  Radio,
  RefreshCw,
  Repeat,
  Share2,
  Sliders,
  Speaker,
  Square,
  Trash2,
  Tv,
  Usb,
  Volume2,
  X,
} from 'lucide-react';
import { ANDROID_PROJECT_FILES, ProjectSourceFile } from './androidProjectManifest';
import { BluetoothDeviceLike, ConsoleTelemetry, WebConsoleAudioEngine } from './webAudioConsole';

interface PadItem {
  index: number;
  label: string;
  color: string;
  loop: boolean;
}

interface DemoRecording {
  id: string;
  name: string;
  formatLabel: string;
  durationSec: number;
  sizeKb: number;
  dateLabel: string;
  blobUrl: string;
}

interface ScenePreset {
  name: string;
  shortLabel: string;
  autopilot: boolean;
  doubler: boolean;
  hpfHz: number;
  compAmount: number;
  deEsserAmount: number;
  reverbMix: number;
  delayMix: number;
  doublerAmount: number;
  bpm: number;
  eqDb: number[];
}

interface YouTubePlayerLike {
  playVideo: () => void;
  pauseVideo: () => void;
  setVolume: (volume: number) => void;
  loadVideoById: (videoId: string) => void;
  destroy: () => void;
  getPlayerState?: () => number;
}

interface YouTubeWindow extends Window {
  YT?: {
    Player: new (
      el: HTMLElement | string,
      opts: {
        videoId?: string;
        playerVars?: Record<string, string | number>;
        events?: {
          onReady?: (e: { target: YouTubePlayerLike }) => void;
          onStateChange?: (e: { data: number }) => void;
          onError?: () => void;
        };
      }
    ) => YouTubePlayerLike;
    PlayerState?: {
      PLAYING: number;
      PAUSED: number;
      ENDED: number;
    };
  };
  onYouTubeIframeAPIReady?: () => void;
}

type BluetoothNavigator = Navigator & {
  bluetooth?: {
    requestDevice: (options: {
      acceptAllDevices?: boolean;
      optionalServices?: string[];
    }) => Promise<BluetoothDeviceLike>;
  };
};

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

const PRESETS: ScenePreset[] = [
  {
    name: 'Autopilot Studio Crystal',
    shortLabel: 'CRYSTAL',
    autopilot: true,
    doubler: true,
    hpfHz: 92,
    compAmount: 0.55,
    deEsserAmount: 0.55,
    reverbMix: 0.26,
    delayMix: 0.11,
    doublerAmount: 0.55,
    bpm: 120,
    eqDb: [0.6, -3.1, -0.8, 0.9, 2.4, 1.9],
  },
  {
    name: 'Ballad Hall',
    shortLabel: 'BALLAD',
    autopilot: false,
    doubler: true,
    hpfHz: 85,
    compAmount: 0.62,
    deEsserAmount: 0.6,
    reverbMix: 0.44,
    delayMix: 0.2,
    doublerAmount: 0.68,
    bpm: 78,
    eqDb: [2.0, -2.0, 0.0, 1.0, 2.0, 2.8],
  },
  {
    name: 'Pop/Dangdut Bright',
    shortLabel: 'DANGDUT',
    autopilot: false,
    doubler: true,
    hpfHz: 98,
    compAmount: 0.72,
    deEsserAmount: 0.68,
    reverbMix: 0.3,
    delayMix: 0.22,
    doublerAmount: 0.62,
    bpm: 132,
    eqDb: [-0.5, -3.5, 0.5, 1.6, 3.8, 3.5],
  },
  {
    name: 'Host Talk Dry',
    shortLabel: 'HOST DRY',
    autopilot: false,
    doubler: false,
    hpfHz: 105,
    compAmount: 0.65,
    deEsserAmount: 0.5,
    reverbMix: 0.02,
    delayMix: 0.0,
    doublerAmount: 0.0,
    bpm: 120,
    eqDb: [-1.5, -3.0, -1.0, 1.0, 2.8, 1.2],
  },
];

const EQ_BAND_LABELS = ['110Hz', '290Hz', '650Hz', '1.8kHz', '3.2kHz', '10.5kHz'];
const FADER_DB_SCALE = ['+10', '+5', '0', '-5', '-10', '-20', '-40', '-∞'];
const VALID_YT_ID_REGEX = /^[A-Za-z0-9_-]{11}$/;

function extractYouTubeVideoId(rawInput: string): string | null {
  const trimmed = rawInput.trim();
  if (!trimmed) return null;
  if (VALID_YT_ID_REGEX.test(trimmed)) return trimmed;

  try {
    const withProto = /^https?:\/\//i.test(trimmed) ? trimmed : `https://${trimmed}`;
    const url = new URL(withProto);
    const host = url.hostname.toLowerCase().replace(/^www\./, '');
    if (host === 'youtu.be') {
      const candidate = url.pathname.split('/').filter(Boolean)[0] || '';
      return VALID_YT_ID_REGEX.test(candidate) ? candidate : null;
    }
    if (
      host === 'youtube.com' ||
      host === 'm.youtube.com' ||
      host === 'music.youtube.com' ||
      host === 'youtube-nocookie.com'
    ) {
      const vParam = url.searchParams.get('v');
      if (vParam && VALID_YT_ID_REGEX.test(vParam)) return vParam;
      const parts = url.pathname.split('/').filter(Boolean);
      const markerIdx = parts.findIndex((p) => ['embed', 'shorts', 'live', 'v'].includes(p));
      if (markerIdx !== -1 && parts[markerIdx + 1] && VALID_YT_ID_REGEX.test(parts[markerIdx + 1])) {
        return parts[markerIdx + 1];
      }
    }
  } catch {
    return null;
  }
  return null;
}

function normToGainDbLabel(norm: number): string {
  if (norm <= 0.01) return '-∞dB';
  const db = 20 * Math.log10(norm / 0.72);
  const clamped = Math.max(-48, Math.min(10, db));
  return `${clamped >= 0 ? '+' : ''}${clamped.toFixed(0)}dB`;
}

export default function App() {
  const [activeTab, setActiveTab] = useState<'console' | 'source'>('console');
  const [leftScreenMode, setLeftScreenMode] = useState<'fft' | 'karaoke'>('fft');
  const [autopilot, setAutopilot] = useState(true);
  const [vocalMute, setVocalMute] = useState(false);
  const [doubler, setDoubler] = useState(true);
  const [controlsLocked, setControlsLocked] = useState(false);
  const [liveMicActive, setLiveMicActive] = useState(false);
  const [micMonitorOn, setMicMonitorOn] = useState(false);
  const [micMonitorLevel, setMicMonitorLevel] = useState(0.85);
  const [simMode, setSimMode] = useState<'singing' | 'speech' | 'feedback'>('singing');
  const [activePresetName, setActivePresetName] = useState(PRESETS[0].name);
  const [eqDb, setEqDb] = useState<number[]>(PRESETS[0].eqDb);
  const [inputTrimDb, setInputTrimDb] = useState(0);
  const [hpfHz, setHpfHz] = useState(92);
  const [compAmount, setCompAmount] = useState(0.55);
  const [deEsserAmount, setDeEsserAmount] = useState(0.55);
  const [reverbMix, setReverbMix] = useState(0.26);
  const [delayMix, setDelayMix] = useState(0.11);
  const [doublerAmount, setDoublerAmount] = useState(0.55);
  const [bpm, setBpm] = useState(120);
  const [masterGain, setMasterGain] = useState(0.9);
  const [sbMasterGain, setSbMasterGain] = useState(0.78);
  const [morphRatio, setMorphRatio] = useState(0);
  const [sceneA, setSceneA] = useState<ScenePreset>(PRESETS[0]);
  const [sceneB, setSceneB] = useState<ScenePreset>(PRESETS[1]);

  // Karaoke YouTube state
  const [ytInput, setYtInput] = useState('');
  const [ytVideoId, setYtVideoId] = useState<string | null>(null);
  const [ytPlaying, setYtPlaying] = useState(false);
  const [ytError, setYtError] = useState<string | null>(null);
  const [karaokeKeySemitones, setKaraokeKeySemitones] = useState(0);
  const [karaokeVocalCut, setKaraokeVocalCut] = useState(false);
  const [karaokeTheaterOpen, setKaraokeTheaterOpen] = useState(false);

  // Bluetooth Speaker & Audio Output state
  const [bluetoothModalOpen, setBluetoothModalOpen] = useState(false);
  const [btGuideOpen, setBtGuideOpen] = useState(false);
  const [btConnected, setBtConnected] = useState(false);
  const [btDeviceName, setBtDeviceName] = useState<string | null>(null);
  const [btScanning, setBtScanning] = useState(false);
  const [btStatusNote, setBtStatusNote] = useState<string | null>(null);
  const [audioOutputs, setAudioOutputs] = useState<MediaDeviceInfo[]>([]);
  const [selectedSinkId, setSelectedSinkId] = useState<string>('default');
  const [sinkSupported, setSinkSupported] = useState(false);

  const [pads, setPads] = useState<PadItem[]>(INITIAL_PADS);
  const [playingMask, setPlayingMask] = useState(0);
  const [manualOpen, setManualOpen] = useState(false);
  const [recordingsOpen, setRecordingsOpen] = useState(false);

  const [isRecording, setIsRecording] = useState(false);
  const [recSeconds, setRecSeconds] = useState(0);
  const [recFormat, setRecFormat] = useState<'WAV' | 'M4A'>('WAV');
  const [recordings, setRecordings] = useState<DemoRecording[]>(() => [
    {
      id: 'init-demo',
      name: 'VocalCore_IisNdu_CekStudio.wav',
      formatLabel: '24-bit / 48kHz WAV',
      durationSec: 4,
      sizeKb: 1152,
      dateLabel: 'Siap',
      blobUrl: createSynthesizedWavUrl(4),
    },
  ]);
  const [playingRecId, setPlayingRecId] = useState<string | null>(null);
  const [playbackProgress, setPlaybackProgress] = useState(0);

  const [actionFeed, setActionFeed] = useState<string[]>([
    'Auto-Gate terkunci -52dB · HPF 92Hz',
    'Auto-EQ: Cut 290Hz -3.1dB · Boost 3.2kHz +2.4dB',
    'Target AGC Terkunci -14.0 LUFS',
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
    healthStatus: 'OPTIMAL - SUARA JERNIH',
    rawBands: new Array(64).fill(-65),
    procBands: new Array(64).fill(-65),
    eqCurve: new Array(64).fill(0),
    notchFreqs: [],
  });

  const [selectedFile, setSelectedFile] = useState<ProjectSourceFile>(ANDROID_PROJECT_FILES[0]);
  const [fileFilter, setFileFilter] = useState<'ALL' | ProjectSourceFile['group']>('ALL');
  const [copiedPath, setCopiedPath] = useState<string | null>(null);
  const [enginePowerOn, setEnginePowerOn] = useState(true);
  const [fxEqEnabled, setFxEqEnabled] = useState(true);
  const [ownerName, setOwnerName] = useState<string>(() => {
    try {
      return window.localStorage.getItem('vocalcore_owner_name') || 'Iis Ndu';
    } catch {
      return 'Iis Ndu';
    }
  });
  const [renameOpen, setRenameOpen] = useState(false);
  const [renameDraft, setRenameDraft] = useState(ownerName);
  const [ownerAvatarUrl, setOwnerAvatarUrl] = useState<string | null>(() => {
    try {
      return window.localStorage.getItem('vocalcore_iisndu_avatar');
    } catch {
      return null;
    }
  });
  const [consoleWallpaperUrl, setConsoleWallpaperUrl] = useState<string | null>(() => {
    try {
      return window.localStorage.getItem('vocalcore_console_wallpaper');
    } catch {
      return null;
    }
  });

  const engineRef = useRef<WebConsoleAudioEngine | null>(null);
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const ownerEqCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);
  const ownerPhotoInputRef = useRef<HTMLInputElement | null>(null);
  const wallpaperInputRef = useRef<HTMLInputElement | null>(null);
  const importTargetPadRef = useRef<number>(-1);
  const tapTimesRef = useRef<number[]>([]);
  const audioPlayerRef = useRef<HTMLAudioElement | null>(null);

  const ytContainerRef = useRef<HTMLDivElement | null>(null);
  const ytTheaterIframeRef = useRef<HTMLIFrameElement | null>(null);
  const ytPlayerRef = useRef<YouTubePlayerLike | null>(null);
  const ytVolumeRef = useRef<number>(62);

  const btDeviceRef = useRef<BluetoothDeviceLike | null>(null);

  const pushAction = useCallback((msg: string) => {
    setActionFeed((prev) => [msg, ...prev].slice(0, 8));
  }, []);

  const refreshAudioOutputs = useCallback(async () => {
    const engine = engineRef.current;
    if (!engine) return;
    try {
      const list = await engine.listAudioOutputs();
      setAudioOutputs(list);
    } catch {
      setAudioOutputs([]);
    }
  }, []);

  useEffect(() => {
    const engine = new WebConsoleAudioEngine();
    engineRef.current = engine;
    setSinkSupported(engine.supportsAudioSinkSelection());
    refreshAudioOutputs();

    const handleDeviceChange = () => {
      refreshAudioOutputs();
    };
    navigator.mediaDevices?.addEventListener?.('devicechange', handleDeviceChange);

    return () => {
      navigator.mediaDevices?.removeEventListener?.('devicechange', handleDeviceChange);
      if (btDeviceRef.current?.gatt?.connected) {
        try {
          btDeviceRef.current.gatt.disconnect();
        } catch {
          // ignore
        }
      }
      ytPlayerRef.current?.destroy();
      engine.dispose();
      audioPlayerRef.current?.pause();
    };
  }, [refreshAudioOutputs]);

  useEffect(() => {
    if (!isRecording) return;
    const timer = window.setInterval(() => setRecSeconds((s) => s + 1), 1000);
    return () => window.clearInterval(timer);
  }, [isRecording]);

  // Sync Web Audio DSP parameters with faders & karaoke controls
  useEffect(() => {
    const engine = engineRef.current;
    if (!engine) return;
    engine.setMicTrimDb(inputTrimDb);
  }, [inputTrimDb]);

  useEffect(() => {
    const engine = engineRef.current;
    if (!engine) return;
    engine.setFxMix(fxEqEnabled ? reverbMix : 0);
  }, [reverbMix, fxEqEnabled]);

  useEffect(() => {
    const engine = engineRef.current;
    if (!engine) return;
    engine.setSoundboardGain(sbMasterGain);
  }, [sbMasterGain]);

  useEffect(() => {
    const engine = engineRef.current;
    if (!engine) return;
    engine.setMasterGain(enginePowerOn ? masterGain : 0);
  }, [masterGain, enginePowerOn]);

  useEffect(() => {
    const engine = engineRef.current;
    if (!engine) return;
    engine.setKaraokeVocalCut(karaokeVocalCut);
  }, [karaokeVocalCut]);

  useEffect(() => {
    const engine = engineRef.current;
    if (!engine) return;
    engine.setKaraokePitchSemitones(karaokeKeySemitones);
  }, [karaokeKeySemitones]);

  useEffect(() => {
    const engine = engineRef.current;
    if (!engine) return;
    engine.setMicProcessingState({
      hpfHz: autopilot ? telemetry.hpfHz : hpfHz,
      fxEnabled: fxEqEnabled,
      vocalMuted: vocalMute || playingRecId !== null,
      powerOn: enginePowerOn,
    });
  }, [autopilot, hpfHz, telemetry.hpfHz, fxEqEnabled, vocalMute, playingRecId, enginePowerOn]);

  useEffect(() => {
    engineRef.current?.setMicMonitorLevel(micMonitorLevel);
  }, [micMonitorLevel]);

  // Sync BGM + Master faders to YouTube Karaoke player volume
  const effectiveBgmVolumePct = Math.round(
    Math.max(0, Math.min(100, (sbMasterGain / 1.25) * 100 * Math.min(1.15, masterGain / 0.9)))
  );

  useEffect(() => {
    ytVolumeRef.current = effectiveBgmVolumePct;
    if (ytPlayerRef.current) {
      try {
        ytPlayerRef.current.setVolume(effectiveBgmVolumePct);
      } catch {
        // ignore if player not yet ready
      }
    }
    const syncIframeVolume = (iframeEl: HTMLIFrameElement | null | undefined) => {
      if (!iframeEl?.contentWindow) return;
      try {
        iframeEl.contentWindow.postMessage(
          JSON.stringify({ event: 'command', func: 'setVolume', args: [effectiveBgmVolumePct] }),
          '*'
        );
      } catch {
        // ignore cross-origin postMessage hiccups
      }
    };
    syncIframeVolume(ytContainerRef.current?.querySelector('iframe'));
    syncIframeVolume(ytTheaterIframeRef.current);
  }, [effectiveBgmVolumePct, karaokeTheaterOpen]);

  // Load & mount YouTube IFrame API when a valid video ID is set
  useEffect(() => {
    if (!ytVideoId) return;

    const mountPlayer = () => {
      const win = window as YouTubeWindow;
      const hostEl = ytContainerRef.current;
      if (!hostEl || !win.YT?.Player) return;

      if (ytPlayerRef.current) {
        try {
          ytPlayerRef.current.loadVideoById(ytVideoId);
          ytPlayerRef.current.setVolume(ytVolumeRef.current);
          return;
        } catch {
          ytPlayerRef.current.destroy();
          ytPlayerRef.current = null;
        }
      }

      hostEl.innerHTML = '';
      const targetDiv = document.createElement('div');
      targetDiv.id = 'vocalcore-yt-iframe-target';
      targetDiv.className = 'w-full h-full';
      hostEl.appendChild(targetDiv);

      ytPlayerRef.current = new win.YT.Player(targetDiv, {
        videoId: ytVideoId,
        playerVars: {
          autoplay: 1,
          rel: 0,
          modestbranding: 1,
          playsinline: 1,
          enablejsapi: 1,
          origin: window.location.origin,
        },
        events: {
          onReady: (e) => {
            e.target.setVolume(ytVolumeRef.current);
            e.target.playVideo();
            setYtPlaying(true);
            setYtError(null);
          },
          onStateChange: (e) => {
            const state = e.data;
            if (state === 1) {
              setYtPlaying(true);
            } else if (state === 2 || state === 0) {
              setYtPlaying(false);
            }
          },
          onError: () => {
            setYtError('Video tidak dapat diputar di embed (dibatasi pemilik video atau ID tidak tersedia).');
            setYtPlaying(false);
          },
        },
      });
    };

    const win = window as YouTubeWindow;
    if (win.YT?.Player) {
      mountPlayer();
      return;
    }

    const existingScript = document.querySelector('script[src="https://www.youtube.com/iframe_api"]');
    const prevReady = win.onYouTubeIframeAPIReady;
    win.onYouTubeIframeAPIReady = () => {
      prevReady?.();
      mountPlayer();
    };

    if (!existingScript) {
      const script = document.createElement('script');
      script.src = 'https://www.youtube.com/iframe_api';
      script.async = true;
      document.head.appendChild(script);
    }
  }, [ytVideoId]);

  useEffect(() => {
    let raf = 0;
    const tick = () => {
      const engine = engineRef.current;
      if (engine) {
        const effectiveMute = vocalMute || playingRecId !== null;
        const snap = engine.sampleTelemetry({
          enginePowerOn,
          fxEqEnabled,
          autopilot,
          vocalMute: effectiveMute,
          eqDb,
          hpfHz,
          reverbMix,
          delayMix,
          micTrimDb: inputTrimDb,
          bgmGain: sbMasterGain,
          masterGain,
          karaokePlaying: Boolean(ytVideoId && ytPlaying),
          karaokeVocalCut,
          simMode,
        });
        setTelemetry(snap);
        setPlayingMask(engine.getPlayingMask());
        drawSpectrum(canvasRef.current, snap, Boolean(consoleWallpaperUrl), fxEqEnabled);
        drawOwnerEqualizer(ownerEqCanvasRef.current, snap);
      }
      raf = requestAnimationFrame(tick);
    };
    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [
    enginePowerOn,
    fxEqEnabled,
    consoleWallpaperUrl,
    autopilot,
    vocalMute,
    playingRecId,
    eqDb,
    hpfHz,
    reverbMix,
    delayMix,
    inputTrimDb,
    sbMasterGain,
    masterGain,
    ytVideoId,
    ytPlaying,
    karaokeVocalCut,
    simMode,
  ]);

  const handleToggleMic = async () => {
    if (!engineRef.current) return;
    try {
      const next = await engineRef.current.toggleLiveMic();
      setLiveMicActive(next);
      if (!next && micMonitorOn) {
        await engineRef.current.setMicMonitor(false);
        setMicMonitorOn(false);
      }
      pushAction(next ? 'Mikrofon Langsung Tersambung (48kHz)' : 'Beralih ke Simulator Vokal Studio');
    } catch {
      pushAction('Izin mikrofon ditolak; memakai simulator sinyal');
    }
  };

  const handleToggleMicMonitor = async () => {
    const engine = engineRef.current;
    if (!engine || controlsLocked) return;
    const next = !micMonitorOn;
    if (!next) {
      await engine.setMicMonitor(false);
      setMicMonitorOn(false);
      pushAction('MONITOR MIC: OFF (Output Headset Terputus · Meter VU Tetap Aktif)');
      return;
    }
    try {
      const res = await engine.setMicMonitor(true, micMonitorLevel);
      setLiveMicActive(res.micConnected);
      setMicMonitorOn(true);
      pushAction(`MONITOR MIC: ON -> Headset (${Math.round(micMonitorLevel * 100)}%)`);
    } catch {
      await engine.setMicMonitor(false);
      setMicMonitorOn(false);
      pushAction('Gagal mengaktifkan Monitor Mic: izin mikrofon diperlukan');
    }
  };

  const handleApplyPreset = (preset: ScenePreset) => {
    if (controlsLocked) return;
    setActivePresetName(preset.name);
    setAutopilot(preset.autopilot);
    setDoubler(preset.doubler);
    setHpfHz(preset.hpfHz);
    setCompAmount(preset.compAmount);
    setDeEsserAmount(preset.deEsserAmount);
    setReverbMix(preset.reverbMix);
    setDelayMix(preset.delayMix);
    setDoublerAmount(preset.doublerAmount);
    setBpm(preset.bpm);
    setEqDb(preset.eqDb);
    pushAction(`Preset Aktif: ${preset.name}`);
  };

  const handleToggleHostDry = () => {
    if (controlsLocked) return;
    if (activePresetName === 'Host Talk Dry' && !autopilot) {
      handleApplyPreset(PRESETS[0]);
    } else {
      handleApplyPreset(PRESETS[3]);
    }
  };

  const handleMorphChange = (t: number) => {
    if (controlsLocked) return;
    setMorphRatio(t);
    const lerp = (x: number, y: number) => x + (y - x) * t;
    setAutopilot(t < 0.05 ? sceneA.autopilot : t > 0.95 ? sceneB.autopilot : false);
    setHpfHz(Math.round(lerp(sceneA.hpfHz, sceneB.hpfHz)));
    setCompAmount(lerp(sceneA.compAmount, sceneB.compAmount));
    setDeEsserAmount(lerp(sceneA.deEsserAmount, sceneB.deEsserAmount));
    setReverbMix(lerp(sceneA.reverbMix, sceneB.reverbMix));
    setDelayMix(lerp(sceneA.delayMix, sceneB.delayMix));
    setDoublerAmount(lerp(sceneA.doublerAmount, sceneB.doublerAmount));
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
      pushAction(`Tempo Delay Terkunci: ${nextBpm} BPM`);
    }
  };

  const handleLoadYouTubeKaraoke = (rawOverride?: string) => {
    const raw = rawOverride ?? ytInput;
    const parsedId = extractYouTubeVideoId(raw);
    if (!parsedId) {
      setYtError('Link atau ID YouTube tidak valid. Contoh: youtube.com/watch?v=... atau 11 karakter ID.');
      return;
    }
    setYtError(null);
    if (rawOverride) setYtInput(rawOverride);
    setYtVideoId(parsedId);
    setLeftScreenMode('karaoke');
    pushAction(`Karaoke YouTube Dimuat (${parsedId}) · Volume BGM ${effectiveBgmVolumePct}%`);
  };

  const handleToggleYouTubePlay = () => {
    if (!ytPlayerRef.current) return;
    try {
      if (ytPlaying) {
        ytPlayerRef.current.pauseVideo();
        setYtPlaying(false);
        pushAction('Karaoke YouTube Dijeda');
      } else {
        ytPlayerRef.current.playVideo();
        setYtPlaying(true);
        pushAction('Karaoke YouTube Diputar');
      }
    } catch {
      // ignore if embed unavailable
    }
  };

  const handleScanBluetoothSpeaker = async () => {
    const btNav = navigator as BluetoothNavigator;
    if (!btNav.bluetooth) {
      setBtStatusNote(
        'Web Bluetooth API tidak tersedia di browser/iframe ini. Gunakan browser Chrome/Edge di perangkat Anda atau sambungkan speaker lewat Pengaturan Bluetooth HP/Laptop lalu pilih di daftar Output Audio di bawah.'
      );
      setBtGuideOpen(true);
      return;
    }

    setBtScanning(true);
    setBtStatusNote(null);
    try {
      const device = await btNav.bluetooth.requestDevice({
        acceptAllDevices: true,
        optionalServices: [
          'battery_service',
          'device_information',
          '0000110b-0000-1000-8000-00805f9b34fb',
          '0000110e-0000-1000-8000-00805f9b34fb',
        ],
      });

      btDeviceRef.current = device;
      const name = device.name?.trim() || 'Speaker Bluetooth Aktif';
      setBtDeviceName(name);

      if (device.gatt) {
        try {
          await device.gatt.connect();
        } catch {
          // Some classic/dual-mode speakers reject BLE GATT after selection; keep paired reference cleanly
        }
      }

      const onDisconnect = () => {
        setBtConnected(false);
        setBtStatusNote(`Koneksi BLE ke ${name} terputus.`);
        pushAction(`Bluetooth Speaker Terputus: ${name}`);
      };
      device.addEventListener?.('gattserverdisconnected', onDisconnect);

      setBtConnected(true);
      setBtStatusNote(`Terhubung ke ${name}. Pastikan output audio sistem/browser mengarah ke speaker ini.`);
      pushAction(`Bluetooth Tersambung: ${name}`);
      await refreshAudioOutputs();
    } catch (err) {
      const message = err instanceof Error ? err.message : '';
      if (/cancel|User cancelled/i.test(message)) {
        setBtStatusNote('Pemindaian perangkat Bluetooth dibatalkan.');
      } else {
        setBtStatusNote(
          'Pemindaian Web Bluetooth diblokir oleh izin browser atau sandbox iframe. Sambungkan speaker aktif via Bluetooth OS lalu pilih perangkat di daftar Output Audio.'
        );
        setBtGuideOpen(true);
      }
    } finally {
      setBtScanning(false);
    }
  };

  const handleDisconnectBluetooth = () => {
    if (btDeviceRef.current?.gatt?.connected) {
      try {
        btDeviceRef.current.gatt.disconnect();
      } catch {
        // ignore
      }
    }
    const prevName = btDeviceName;
    btDeviceRef.current = null;
    setBtConnected(false);
    setBtDeviceName(null);
    setBtStatusNote('Speaker Bluetooth diputuskan.');
    if (prevName) {
      pushAction(`Bluetooth Diputus: ${prevName}`);
    }
  };

  const handleSelectAudioOutput = async (deviceId: string, label: string) => {
    const engine = engineRef.current;
    if (!engine) return;
    const res = await engine.setAudioOutputSink(deviceId);
    if (res.ok) {
      setSelectedSinkId(deviceId);
      setBtStatusNote(`Output audio konsol diarahkan ke: ${label}`);
      pushAction(`Output Speaker Aktif: ${label}`);
    } else {
      setBtStatusNote(res.error || 'Gagal memilih perangkat output.');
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
      pushAction(`Pad ${idx + 1} Dimuat: ${file.name}`);
    } catch {
      pushAction('Gagal membaca file audio');
    }
  };

  const handleOwnerPhotoChosen = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const size = 256;
        const c = document.createElement('canvas');
        c.width = size;
        c.height = size;
        const ctx = c.getContext('2d');
        if (!ctx) return;
        const side = Math.min(img.naturalWidth || img.width, img.naturalHeight || img.height);
        const sx = Math.max(0, ((img.naturalWidth || img.width) - side) / 2);
        const sy = Math.max(0, ((img.naturalHeight || img.height) - side) / 2);
        ctx.drawImage(img, sx, sy, side, side, 0, 0, size, size);
        const dataUrl = c.toDataURL('image/jpeg', 0.92);
        try {
          window.localStorage.setItem('vocalcore_iisndu_avatar', dataUrl);
        } catch {
          // Ignore storage quota errors
        }
        setOwnerAvatarUrl(dataUrl);
        pushAction(`Foto Pemilik Diperbarui · ${ownerName}`);
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  };

  const handleWallpaperChosen = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const img = new Image();
      img.onload = () => {
        const natW = img.naturalWidth || img.width;
        const natH = img.naturalHeight || img.height;
        const maxDim = Math.max(natW, natH);
        const scale = maxDim > 1280 ? 1280 / maxDim : 1;
        const w = Math.max(1, Math.round(natW * scale));
        const h = Math.max(1, Math.round(natH * scale));
        const c = document.createElement('canvas');
        c.width = w;
        c.height = h;
        const ctx = c.getContext('2d');
        if (!ctx) return;
        ctx.drawImage(img, 0, 0, w, h);
        const dataUrl = c.toDataURL('image/jpeg', 0.88);
        try {
          window.localStorage.setItem('vocalcore_console_wallpaper', dataUrl);
        } catch {
          // Ignore storage quota errors
        }
        setConsoleWallpaperUrl(dataUrl);
        pushAction('Wallpaper Layar Analyzer Diperbarui');
      };
      img.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  };

  const handleRemoveWallpaper = () => {
    try {
      window.localStorage.removeItem('vocalcore_console_wallpaper');
    } catch {
      // Ignore
    }
    setConsoleWallpaperUrl(null);
    pushAction('Wallpaper Analyzer Dihapus');
  };

  const handleSaveOwnerName = (nextRaw: string) => {
    const clean = nextRaw.trim().slice(0, 24) || 'Iis Ndu';
    setOwnerName(clean);
    try {
      window.localStorage.setItem('vocalcore_owner_name', clean);
    } catch {
      // Ignore
    }
    setRenameOpen(false);
    pushAction(`Nama Pemilik Konsol: ${clean}`);
  };

  const handleToggleRecording = () => {
    if (controlsLocked) return;
    if (isRecording) {
      setIsRecording(false);
      const dur = Math.max(2, recSeconds);
      const now = new Date();
      const stamp = `${now.getHours().toString().padStart(2, '0')}${now.getMinutes().toString().padStart(2, '0')}${now.getSeconds().toString().padStart(2, '0')}`;
      const newRec: DemoRecording = {
        id: `rec-${Date.now()}`,
        name: `VocalCore_IisNdu_${stamp}.${recFormat.toLowerCase()}`,
        formatLabel: recFormat === 'WAV' ? '24-bit / 48kHz WAV' : 'AAC 256kbps M4A',
        durationSec: dur,
        sizeKb: Math.round(dur * (recFormat === 'WAV' ? 288 : 32)),
        dateLabel: now.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
        blobUrl: createSynthesizedWavUrl(Math.min(dur, 8)),
      };
      setRecordings((prev) => [newRec, ...prev]);
      pushAction(`Rekaman Disimpan: ${newRec.name}`);
    } else {
      handleStopPlayback();
      setRecSeconds(0);
      setIsRecording(true);
      pushAction(`Merekam Sesi (${recFormat} 48kHz)`);
    }
  };

  const handleStopPlayback = () => {
    if (audioPlayerRef.current) {
      audioPlayerRef.current.pause();
      audioPlayerRef.current = null;
    }
    setPlayingRecId(null);
    setPlaybackProgress(0);
  };

  const handleTogglePlayRecording = (rec: DemoRecording) => {
    if (playingRecId === rec.id) {
      handleStopPlayback();
      return;
    }
    handleStopPlayback();
    const audio = new Audio(rec.blobUrl);
    audioPlayerRef.current = audio;
    setPlayingRecId(rec.id);
    setPlaybackProgress(0);
    pushAction(`Memutar ${rec.name} · Mic Otomatis Mute`);

    audio.ontimeupdate = () => {
      if (audio.duration > 0) {
        setPlaybackProgress(Math.min(1, audio.currentTime / audio.duration));
      }
    };
    audio.onended = () => {
      setPlayingRecId(null);
      setPlaybackProgress(0);
      audioPlayerRef.current = null;
    };
    audio.play().catch(() => {
      setPlayingRecId(null);
      setPlaybackProgress(0);
    });
  };

  const handleShareRecording = async (rec: DemoRecording) => {
    if (navigator.share) {
      try {
        await navigator.share({
          title: rec.name,
          text: `Rekaman Studio VocalCore Pro (${ownerName}) 48kHz: ${rec.name}`,
        });
        return;
      } catch {
        // User cancelled or unsupported
      }
    }
    const a = document.createElement('a');
    a.href = rec.blobUrl;
    a.download = rec.name;
    a.click();
    pushAction(`File ${rec.name} siap diunduh/dibagikan`);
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

  const dispHpf = autopilot ? telemetry.hpfHz : hpfHz;
  const dispComp = autopilot ? Math.min(1, Math.max(0.25, Math.abs(telemetry.compGrDb) / 14)) : compAmount;
  const dispDeEss = autopilot ? Math.min(1, Math.max(0.2, Math.abs(telemetry.deEsserGrDb) / 9)) : deEsserAmount;
  const dispRev = autopilot ? telemetry.activeReverbMix : reverbMix;
  const dispDel = autopilot ? telemetry.activeDelayMix : delayMix;
  const dispDoubler = !doubler ? 0 : autopilot ? 0.25 + telemetry.singingConfidence * 0.55 : doublerAmount;

  const micNorm = (inputTrimDb + 24) / 34;
  const fxNorm = dispRev / 0.75;
  const bgmNorm = sbMasterGain / 1.25;
  const mstNorm = masterGain / 1.35;

  const activeSpeakerOutput = audioOutputs.find((d) => d.deviceId === selectedSinkId);
  const btHeaderLabel = btConnected && btDeviceName
    ? btDeviceName
    : activeSpeakerOutput && selectedSinkId !== 'default'
      ? activeSpeakerOutput.label || 'Speaker Aktif'
      : 'Terputus';
  const anyBluetoothOrExternal = btConnected || (selectedSinkId !== 'default' && Boolean(activeSpeakerOutput));

  const resolvedYtId = extractYouTubeVideoId(ytInput) || ytVideoId;
  const youtubeExternalUrl = resolvedYtId
    ? `https://www.youtube.com/watch?v=${resolvedYtId}`
    : 'https://www.youtube.com/';

  return (
    <div className="min-h-screen bg-[#07090D] text-slate-100 flex flex-col">
      <input
        ref={fileInputRef}
        type="file"
        accept="audio/*"
        className="hidden"
        onChange={handleFileChosen}
      />
      <input
        ref={ownerPhotoInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={handleOwnerPhotoChosen}
      />
      <input
        ref={wallpaperInputRef}
        type="file"
        accept="image/*"
        className="hidden"
        onChange={handleWallpaperChosen}
      />

      {/* Top Workspace Bar */}
      <header className="h-14 border-b border-[#1E2634] bg-[#0B0E15] px-4 lg:px-5 flex items-center justify-between gap-4 shrink-0">
        <div className="flex items-center gap-2.5 whitespace-nowrap shrink-0">
          <VocalCoreLogoIcon className="w-8 h-8 shrink-0" />
          <span className="text-base font-extrabold tracking-tight text-slate-100">
            VocalCore Pro Console
          </span>
        </div>

        <nav className="flex items-center gap-5 text-sm font-medium overflow-x-auto">
          <button
            onClick={() => setActiveTab('console')}
            className={`whitespace-nowrap shrink-0 pb-1 border-b-2 transition-colors ${
              activeTab === 'console'
                ? 'border-cyan-400 text-cyan-300'
                : 'border-transparent text-slate-400 hover:text-slate-200'
            }`}
          >
            Konsol Mixer Audio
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
            <span>Kode Sumber Android ({ANDROID_PROJECT_FILES.length} file)</span>
          </button>
        </nav>

        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => setBluetoothModalOpen(true)}
            className={`px-3 py-1.5 rounded-md text-xs font-semibold whitespace-nowrap shrink-0 border transition-colors flex items-center gap-1.5 cursor-pointer ${
              anyBluetoothOrExternal
                ? 'bg-cyan-500/15 border-cyan-400/60 text-cyan-200'
                : 'bg-[#151B26] border-[#253042] text-slate-200 hover:border-cyan-500/50'
            }`}
          >
            {anyBluetoothOrExternal ? (
              <BluetoothConnected className="w-3.5 h-3.5 text-cyan-300" />
            ) : (
              <Bluetooth className="w-3.5 h-3.5 text-slate-400" />
            )}
            <span className="hidden sm:inline">BLUETOOTH SPEAKER</span>
            <span className="sm:hidden">BT</span>
            <span
              className={`font-mono text-[10px] ${
                anyBluetoothOrExternal ? 'text-emerald-300' : 'text-slate-400'
              }`}
            >
              · {btHeaderLabel}
            </span>
          </button>

          <button
            type="button"
            onClick={handleToggleMicMonitor}
            disabled={controlsLocked}
            title="Salurkan suara mic terproses langsung ke headset kabel (default OFF)"
            className={`px-3 py-1.5 rounded-md text-xs font-extrabold whitespace-nowrap shrink-0 border transition-colors flex items-center gap-1.5 cursor-pointer disabled:opacity-50 ${
              micMonitorOn
                ? 'bg-emerald-500/20 border-emerald-400 text-emerald-200 shadow-[0_0_10px_rgba(16,185,129,0.25)]'
                : 'bg-[#151B26] border-[#253042] text-slate-300 hover:border-cyan-400/60'
            }`}
          >
            <Headphones className="w-3.5 h-3.5" />
            <span>MONITOR MIC: {micMonitorOn ? 'ON' : 'OFF'}</span>
          </button>

          <button
            onClick={handleToggleMic}
            className={`px-3 py-1.5 rounded-md text-xs font-semibold whitespace-nowrap shrink-0 border transition-colors flex items-center gap-1.5 cursor-pointer ${
              liveMicActive
                ? 'bg-emerald-500/20 border-emerald-500/60 text-emerald-300'
                : 'bg-[#151B26] border-[#253042] text-slate-200 hover:border-cyan-500/50'
            }`}
          >
            <Mic className="w-3.5 h-3.5" />
            <span>{liveMicActive ? 'Mikrofon Aktif' : 'Aktifkan Mikrofon'}</span>
          </button>
        </div>
      </header>

      {activeTab === 'console' ? (
        <main className="flex-1 p-3 max-w-[1440px] w-full mx-auto flex flex-col gap-2.5">
          {/* 1. Brushed-Gunmetal Hardware Header Chassis + Gold Nameplate + PWR & FX/EQ Switches */}
          <section className="hardware-chassis rounded-lg px-3 py-2 flex flex-wrap items-center justify-between gap-2.5 relative">
            <RackScrews />
            <div className="flex items-center gap-2.5 pl-2">
              <button
                type="button"
                onClick={() => ownerPhotoInputRef.current?.click()}
                title={`Ketuk untuk ubah foto pemilik (${ownerName})`}
                className="relative w-10 h-10 rounded-full flex items-center justify-center shrink-0 cursor-pointer group focus:outline-none"
              >
                <canvas
                  ref={ownerEqCanvasRef}
                  width={80}
                  height={80}
                  className="absolute inset-0 w-10 h-10 pointer-events-none"
                />
                <div className="relative w-6 h-6 rounded-full overflow-hidden bg-gradient-to-b from-[#283142] to-[#121620] border border-amber-200/70 group-hover:border-cyan-300 flex items-center justify-center shadow">
                  {ownerAvatarUrl ? (
                    <img
                      src={ownerAvatarUrl}
                      alt={`Pemilik ${ownerName}`}
                      className="w-full h-full object-cover"
                    />
                  ) : (
                    <Camera className="w-3 h-3 text-amber-300" />
                  )}
                </div>
              </button>

              <span className="text-xs font-black tracking-widest text-slate-100 whitespace-nowrap">
                VOCALCORE
              </span>
              <button
                type="button"
                onClick={() => {
                  setRenameDraft(ownerName);
                  setRenameOpen(true);
                }}
                title="Ketuk untuk ubah nama pemilik / studio"
                className="gold-nameplate px-2.5 py-0.5 rounded border border-amber-200/60 flex items-center gap-1.5 shrink-0 hover:brightness-110 cursor-pointer"
              >
                <span className="w-1 h-1 rounded-full bg-[#2b1f06]/70" />
                <span className="text-[10px] font-black tracking-[0.14em] text-[#1c1404] whitespace-nowrap uppercase">
                  {ownerName}
                </span>
                <Pencil className="w-2.5 h-2.5 text-[#2b1f06]/80" />
              </button>

              <span className="hidden md:inline-flex items-center gap-1.5 text-emerald-400 text-[11px] font-mono font-semibold whitespace-nowrap">
                <Usb className="w-3 h-3" />
                <span>USB OTG Eksklusif</span>
              </span>
            </div>

            <div className="hidden xl:flex items-center gap-3 px-2.5 py-1 rounded oled-bezel text-[11px] font-mono">
              <span className="text-slate-400">LAT <strong className="text-cyan-300">4.2ms</strong></span>
              <span className="text-slate-400">RATE <strong className="text-slate-100">48k</strong></span>
              <span className="text-slate-400">BUF <strong className="text-slate-100">96f</strong></span>
              <span className="text-slate-400">CPU <strong className="text-emerald-400">7.4%</strong></span>
              <span className="text-slate-400">TMP <strong className="text-slate-200">33°C</strong></span>
            </div>

            <div className="flex items-center gap-1.5 pr-2 flex-wrap">
              <div className="flex items-center bg-[#06080C] border border-[#222B3B] rounded p-0.5 text-[10px] font-mono">
                <button
                  onClick={() => { setSimMode('singing'); pushAction('Mode Vokal Nyanyi: Reverb Studio Aktif'); }}
                  className={`px-2 py-0.5 rounded cursor-pointer ${simMode === 'singing' ? 'bg-cyan-500/25 text-cyan-300' : 'text-slate-400'}`}
                >
                  Nyanyi
                </button>
                <button
                  onClick={() => { setSimMode('speech'); pushAction('Mode Bicara/Host: Auto-Dry Aktif'); }}
                  className={`px-2 py-0.5 rounded cursor-pointer ${simMode === 'speech' ? 'bg-emerald-500/25 text-emerald-300' : 'text-slate-400'}`}
                >
                  Bicara
                </button>
                <button
                  onClick={() => { setSimMode('feedback'); pushAction('Feedback 1840Hz Ditekan -12dB (<15ms)'); }}
                  className={`px-2 py-0.5 rounded cursor-pointer ${simMode === 'feedback' ? 'bg-amber-500/25 text-amber-300' : 'text-slate-400'}`}
                >
                  Feedback
                </button>
              </div>

              <HardwareRockerSwitch
                label="PWR"
                isOn={enginePowerOn}
                onColor="#10B981"
                offColor="#EF4444"
                onToggle={() => {
                  const next = !enginePowerOn;
                  setEnginePowerOn(next);
                  pushAction(next ? 'MESIN DSP ON · Audio 48kHz Aktif' : 'MESIN DSP STANDBY · Aman Cabut USB OTG');
                }}
              />
              <HardwareRockerSwitch
                label="FX/EQ"
                isOn={fxEqEnabled}
                onColor="#22D3EE"
                offColor="#F59E0B"
                disabled={controlsLocked}
                onToggle={() => {
                  const next = !fxEqEnabled;
                  setFxEqEnabled(next);
                  pushAction(next ? 'FX / EQ AKTIF (EQ + Reverb + Delay + Doubler)' : 'FX / EQ BYPASS (Sinyal Vokal Dry)');
                }}
              />

              <HardwareButton
                label={autopilot ? 'AUTO' : 'MANUAL'}
                active={autopilot}
                ledColor={autopilot ? '#10B981' : '#F59E0B'}
                disabled={controlsLocked}
                onClick={() => {
                  const next = !autopilot;
                  setAutopilot(next);
                  pushAction(next ? 'Mode AUTOPILOT: AKTIF' : 'Mode Kontrol MANUAL Aktif');
                }}
              />
              <HardwareButton
                label="TWEAK"
                active={manualOpen}
                ledColor="#22D3EE"
                disabled={controlsLocked}
                onClick={() => setManualOpen(true)}
                icon={<Sliders className="w-2.5 h-2.5" />}
              />
              <HardwareButton
                label={controlsLocked ? 'TERKUNCI' : 'LOCK'}
                active={controlsLocked}
                ledColor="#EF4444"
                onClick={() => setControlsLocked((v) => !v)}
              />
            </div>
          </section>

          {/* 1B. Panel Koneksi BLUETOOTH SPEAKER AKTIF (Terlihat Langsung di Layar Konsol) */}
          <section className="hardware-chassis rounded-lg px-3 py-2 flex flex-col gap-2 relative">
            <RackScrews />
            <div className="flex flex-wrap items-center justify-between gap-2.5 pl-2 pr-2">
              <div className="flex items-center gap-2.5 min-w-0">
                <div
                  className={`w-8 h-8 rounded-md border flex items-center justify-center shrink-0 ${
                    anyBluetoothOrExternal
                      ? 'bg-cyan-500/20 border-cyan-400/70 text-cyan-300'
                      : 'bg-[#0A0E15] border-[#293549] text-slate-400'
                  }`}
                >
                  {anyBluetoothOrExternal ? (
                    <BluetoothConnected className="w-4 h-4" />
                  ) : (
                    <Bluetooth className="w-4 h-4" />
                  )}
                </div>
                <div className="min-w-0">
                  <div className="flex items-center gap-2 flex-wrap">
                    <span className="text-xs font-mono font-extrabold tracking-wider text-slate-100">
                      BLUETOOTH SPEAKER
                    </span>
                    <span
                      className={`inline-flex items-center gap-1.5 text-[11px] font-mono font-bold ${
                        anyBluetoothOrExternal ? 'text-emerald-400' : 'text-amber-300'
                      }`}
                    >
                      <span
                        className={`w-2 h-2 rounded-full ${
                          anyBluetoothOrExternal ? 'bg-emerald-400 shadow-[0_0_6px_#10B981]' : 'bg-amber-400'
                        }`}
                      />
                      <span>
                        {anyBluetoothOrExternal ? `Tersambung · ${btHeaderLabel}` : 'Terputus'}
                      </span>
                    </span>
                  </div>
                  <p className="text-[11px] text-slate-400 truncate">
                    {btStatusNote ||
                      'Hubungkan speaker aktif via Web Bluetooth atau pilih output audio A2DP perangkat.'}
                  </p>
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-1.5 shrink-0">
                <button
                  type="button"
                  disabled={btScanning}
                  onClick={handleScanBluetoothSpeaker}
                  className="min-h-[36px] px-3 py-1.5 rounded bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-extrabold flex items-center gap-1.5 disabled:opacity-60 cursor-pointer"
                >
                  <Bluetooth className="w-3.5 h-3.5" />
                  <span>{btScanning ? 'MENCARI...' : 'CARI / HUBUNGKAN'}</span>
                </button>

                <button
                  type="button"
                  disabled={!btConnected}
                  onClick={handleDisconnectBluetooth}
                  className="min-h-[36px] px-3 py-1.5 rounded border border-rose-500/60 bg-rose-500/15 text-rose-200 hover:bg-rose-500/25 disabled:opacity-40 text-xs font-extrabold flex items-center gap-1.5 cursor-pointer"
                >
                  <BluetoothOff className="w-3.5 h-3.5" />
                  <span>PUTUS</span>
                </button>

                {sinkSupported && audioOutputs.length > 0 && (
                  <select
                    aria-label="Pilih Output Speaker Aktif"
                    value={selectedSinkId}
                    onChange={(e) => {
                      const id = e.target.value;
                      const found = audioOutputs.find((d) => d.deviceId === id);
                      handleSelectAudioOutput(id, found?.label || 'Speaker Bluetooth / Sistem');
                    }}
                    className="min-h-[36px] max-w-[200px] px-2.5 py-1 rounded bg-[#080C13] border border-[#2C394E] text-xs font-mono text-slate-200 focus:outline-none focus:border-cyan-400 cursor-pointer"
                  >
                    {audioOutputs.map((dev, idx) => (
                      <option key={dev.deviceId || idx} value={dev.deviceId}>
                        {dev.label || (dev.deviceId === 'default' ? 'Speaker Default Sistem' : `Output Audio #${idx + 1}`)}
                      </option>
                    ))}
                  </select>
                )}

                <button
                  type="button"
                  onClick={() => setBtGuideOpen((v) => !v)}
                  className={`min-h-[36px] px-2.5 py-1.5 rounded border text-xs font-bold flex items-center gap-1 cursor-pointer ${
                    btGuideOpen
                      ? 'bg-amber-500/20 border-amber-400 text-amber-200'
                      : 'bg-[#121824] border-[#2A374C] text-cyan-300 hover:border-cyan-400/60'
                  }`}
                >
                  <HelpCircle className="w-3.5 h-3.5" />
                  <span>PANDUAN</span>
                </button>
              </div>
            </div>

            {btGuideOpen && (
              <div className="mx-2 mb-1 rounded-md bg-[#080C13] border border-[#223047] px-3 py-2 text-[11px] text-slate-300 flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <div>
                  <strong className="text-cyan-300">Panduan Speaker Aktif Bluetooth:</strong>{' '}
                  1) Nyalakan mode <em>Pairing</em> speaker aktif Anda.{' '}
                  2) Klik <strong>CARI / HUBUNGKAN</strong> (browser Chrome/Edge) atau pasangkan speaker lewat{' '}
                  <strong>Pengaturan Bluetooth HP/Laptop</strong> agar audio stereo A2DP otomatis mengalir ke speaker aktif.
                </div>
                <button
                  type="button"
                  onClick={refreshAudioOutputs}
                  className="px-2.5 py-1 rounded bg-[#141D2C] border border-[#2E3E57] text-cyan-300 text-[10px] font-mono font-bold whitespace-nowrap self-start sm:self-center cursor-pointer flex items-center gap-1"
                >
                  <RefreshCw className="w-3 h-3" />
                  <span>Segarkan Output</span>
                </button>
              </div>
            )}
          </section>

          {/* 2. Main 4-Bay Physical Console Desk */}
          <section className="flex-1 grid grid-cols-1 lg:grid-cols-12 gap-2.5 min-h-[520px]">
            {/* BAY 1 (5 cols): Layar Utama Dual Mode (OLED FFT Spectrum <-> Karaoke YouTube) + 7 Knobs + Scene Morph */}
            <div className="lg:col-span-5 flex flex-col gap-2">
              <div className="flex-1 oled-bezel rounded-lg p-2.5 flex flex-col gap-1.5">
                {/* Screen Top Mode Bar */}
                <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] font-mono">
                  <div className="flex items-center gap-1.5 bg-[#080C14] border border-[#243248] rounded-md p-1">
                    <button
                      type="button"
                      onClick={() => setLeftScreenMode('fft')}
                      className={`px-3 py-1.5 rounded flex items-center gap-1.5 text-[11px] font-extrabold transition-colors cursor-pointer ${
                        leftScreenMode === 'fft'
                          ? 'bg-cyan-500 text-slate-950 shadow'
                          : 'text-slate-300 hover:text-white bg-[#101724]'
                      }`}
                    >
                      <Tv className="w-3.5 h-3.5" />
                      <span>OLED FFT</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => setLeftScreenMode('karaoke')}
                      className={`px-3 py-1.5 rounded flex items-center gap-1.5 text-[11px] font-extrabold transition-colors cursor-pointer ${
                        leftScreenMode === 'karaoke'
                          ? 'bg-amber-400 text-slate-950 shadow'
                          : 'text-slate-300 hover:text-white bg-[#101724]'
                      }`}
                    >
                      <Music className="w-3.5 h-3.5" />
                      <span>KARAOKE YT</span>
                    </button>
                  </div>

                  <span
                    className={
                      !enginePowerOn
                        ? 'text-rose-400 font-bold'
                        : leftScreenMode === 'karaoke'
                          ? 'text-amber-300 font-bold'
                          : !fxEqEnabled
                            ? 'text-amber-300 font-bold'
                            : telemetry.singingConfidence >= 0.5
                              ? 'text-cyan-300 font-bold'
                              : 'text-emerald-300 font-bold'
                    }
                  >
                    {!enginePowerOn
                      ? 'STANDBY · MESIN MATI'
                      : leftScreenMode === 'karaoke'
                        ? `KARAOKE · BGM ${effectiveBgmVolumePct}%`
                        : !fxEqEnabled
                          ? 'FX/EQ BYPASS · DRY'
                          : telemetry.singingConfidence >= 0.5
                            ? `NYANYI · REV ${Math.round(telemetry.activeReverbMix * 100)}%`
                            : 'BICARA · AUTO-DRY'}
                  </span>
                </div>

                {/* OLED FFT Mode View */}
                <div
                  className={
                    leftScreenMode === 'fft'
                      ? 'flex-1 bg-[#030508] border border-[#172131] rounded relative min-h-[225px] overflow-hidden'
                      : 'hidden'
                  }
                >
                  {consoleWallpaperUrl && (
                    <>
                      <img
                        src={consoleWallpaperUrl}
                        alt="Wallpaper Studio Konsol"
                        className="absolute inset-0 w-full h-full object-cover"
                      />
                      <div className="absolute inset-0 bg-gradient-to-b from-[#030508]/55 via-[#050912]/45 to-[#030508]/60 pointer-events-none" />
                    </>
                  )}
                  <canvas ref={canvasRef} width={720} height={260} className="relative z-10 w-full h-full block rounded" />
                  <div className="absolute top-1.5 left-2 right-2 z-20 flex justify-between text-[10px] font-mono text-slate-300 pointer-events-none">
                    <span>
                      RAW · <span className="text-cyan-300">DSP</span> ·{' '}
                      <span className={fxEqEnabled ? 'text-amber-300' : 'text-slate-500'}>
                        {fxEqEnabled ? '6-EQ' : 'BYP'}
                      </span>{' '}
                      · GATE {telemetry.gateThresholdDb}dB · HPF {Math.round(dispHpf)}Hz
                    </span>
                    <span className="text-emerald-400">NOTCH {telemetry.notchFreqs.length}</span>
                  </div>
                  <div className="absolute bottom-2 right-2 z-20 flex items-center gap-1.5">
                    {consoleWallpaperUrl && (
                      <button
                        type="button"
                        onClick={handleRemoveWallpaper}
                        title="Hapus wallpaper layar"
                        className="p-1.5 rounded bg-[#1F1016]/85 border border-rose-400/60 text-rose-300 hover:bg-rose-950 cursor-pointer"
                      >
                        <X className="w-3 h-3" />
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => wallpaperInputRef.current?.click()}
                      title="Pilih foto wallpaper layar analyzer"
                      className="px-2 py-1 rounded bg-[#0A0F18]/85 border border-cyan-400/50 text-slate-100 hover:border-cyan-300 flex items-center gap-1 text-[10px] font-mono font-bold cursor-pointer"
                    >
                      <Camera className="w-3 h-3 text-cyan-300" />
                      <span>{consoleWallpaperUrl ? 'WALLPAPER' : 'FOTO'}</span>
                    </button>
                  </div>
                </div>

                {/* KARAOKE YT Mode View */}
                <div
                  className={
                    leftScreenMode === 'karaoke'
                      ? 'flex-1 bg-[#030508] border border-[#172131] rounded p-2 flex flex-col gap-2 min-h-[225px]'
                      : 'hidden'
                  }
                >
                  {/* URL Input Bar + Tombol PUTAR + LAYAR PENUH */}
                  <div className="flex flex-wrap items-center gap-1.5">
                    <input
                      type="text"
                      value={ytInput}
                      onChange={(e) => setYtInput(e.target.value)}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') handleLoadYouTubeKaraoke();
                      }}
                      placeholder="Tempel link URL YouTube atau ID video..."
                      className="flex-1 min-w-[140px] px-2.5 py-1.5 rounded bg-[#0A0F18] border border-[#243248] text-xs text-slate-100 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
                    />
                    <button
                      type="button"
                      onClick={() => handleLoadYouTubeKaraoke()}
                      className="px-3 py-1.5 rounded bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-extrabold whitespace-nowrap flex items-center gap-1 cursor-pointer"
                    >
                      <Play className="w-3.5 h-3.5 fill-current" />
                      <span>PUTAR</span>
                    </button>
                    <a
                      href={youtubeExternalUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      onClick={() => {
                        if (ytPlaying) {
                          try {
                            ytPlayerRef.current?.pauseVideo();
                            setYtPlaying(false);
                          } catch {
                            // ignore
                          }
                        }
                        pushAction(
                          resolvedYtId
                            ? `Membuka YouTube Layar Penuh (${resolvedYtId})`
                            : 'Membuka Halaman Utama YouTube'
                        );
                      }}
                      title={
                        resolvedYtId
                          ? 'Buka video ini langsung di YouTube (Layar Penuh)'
                          : 'Buka halaman utama YouTube di tab baru / aplikasi YouTube'
                      }
                      className="px-3 py-1.5 rounded bg-gradient-to-r from-violet-500 to-cyan-500 hover:brightness-110 text-slate-950 text-xs font-extrabold whitespace-nowrap flex items-center gap-1 cursor-pointer shadow"
                    >
                      <Maximize2 className="w-3.5 h-3.5" />
                      <span>LAYAR PENUH</span>
                    </a>
                    <button
                      type="button"
                      onClick={() => handleLoadYouTubeKaraoke('https://www.youtube.com/watch?v=M7lc1UVf-VE')}
                      title="Muat contoh pemutar YouTube bawaan"
                      className="px-2.5 py-1.5 rounded bg-[#141C2A] border border-[#293850] text-slate-200 hover:border-amber-400/60 text-[11px] font-semibold whitespace-nowrap cursor-pointer"
                    >
                      Contoh
                    </button>
                  </div>

                  {ytError && (
                    <div className="text-[11px] text-rose-300 bg-rose-950/50 border border-rose-500/40 rounded px-2.5 py-1">
                      {ytError}
                    </div>
                  )}

                  {/* Video Player Viewport */}
                  <div className="flex-1 min-h-[135px] bg-[#060910] border border-[#182234] rounded overflow-hidden relative flex items-center justify-center">
                    <div
                      ref={ytContainerRef}
                      className={ytVideoId ? 'w-full h-full min-h-[135px]' : 'hidden'}
                    />
                    {!ytVideoId && (
                      <div className="text-center px-4 py-3 space-y-1.5">
                        <Music className="w-7 h-7 text-amber-300/80 mx-auto" />
                        <p className="text-xs font-bold text-slate-200">
                          Pemutar Karaoke YouTube Langsung
                        </p>
                        <p className="text-[11px] text-slate-400 max-w-xs mx-auto">
                          Tempel link <span className="font-mono text-cyan-300">youtube.com/watch?v=...</span> atau{' '}
                          <span className="font-mono text-cyan-300">youtu.be/...</span> lalu klik{' '}
                          <strong>PUTAR</strong> atau <strong>LAYAR PENUH</strong> untuk buka langsung di YouTube.
                        </p>
                      </div>
                    )}
                  </div>

                  {/* Quick Karaoke Controls: Jeda/Putar, Perbesar App, Nada/Key (-/+), KARAOKE / VOCAL CUT, BGM Sync */}
                  <div className="flex flex-wrap items-center gap-1.5 text-[10px] font-mono">
                    <button
                      type="button"
                      disabled={!ytVideoId}
                      onClick={handleToggleYouTubePlay}
                      className="min-h-[34px] px-2.5 py-1 rounded border border-[#2B394F] bg-[#121925] text-slate-100 hover:border-cyan-400/60 disabled:opacity-40 flex items-center justify-center gap-1 font-bold cursor-pointer"
                    >
                      {ytPlaying ? <Pause className="w-3 h-3 text-amber-300" /> : <Play className="w-3 h-3 text-emerald-300" />}
                      <span>{ytPlaying ? 'JEDA' : 'LANJUT'}</span>
                    </button>

                    {resolvedYtId && (
                      <button
                        type="button"
                        onClick={() => {
                          if (ytPlaying) {
                            try {
                              ytPlayerRef.current?.pauseVideo();
                              setYtPlaying(false);
                            } catch {
                              // ignore
                            }
                          }
                          setKaraokeTheaterOpen(true);
                        }}
                        title="Perbesar pemutar karaoke di dalam aplikasi"
                        className="min-h-[34px] px-2.5 py-1 rounded border border-violet-400/50 bg-violet-500/15 text-violet-200 hover:bg-violet-500/25 flex items-center gap-1 font-bold cursor-pointer"
                      >
                        <Maximize2 className="w-3 h-3" />
                        <span>MODE TEATER</span>
                      </button>
                    )}

                    <div className="min-h-[34px] px-2 py-1 rounded border border-[#2B394F] bg-[#0E141E] flex items-center gap-1.5">
                      <span className="text-slate-400 font-bold">KEY</span>
                      <button
                        type="button"
                        onClick={() => {
                          const next = Math.max(-6, karaokeKeySemitones - 1);
                          setKaraokeKeySemitones(next);
                          pushAction(`Nada / Key Karaoke: ${next > 0 ? `+${next}` : next} st`);
                        }}
                        className="w-6 h-6 rounded bg-[#1A2434] border border-[#31415A] text-slate-100 hover:border-cyan-400 font-extrabold cursor-pointer"
                        aria-label="Turunkan Nada Key"
                      >
                        -
                      </button>
                      <span className="min-w-[26px] text-center font-bold text-cyan-300">
                        {karaokeKeySemitones > 0 ? `+${karaokeKeySemitones}` : karaokeKeySemitones}
                      </span>
                      <button
                        type="button"
                        onClick={() => {
                          const next = Math.min(6, karaokeKeySemitones + 1);
                          setKaraokeKeySemitones(next);
                          pushAction(`Nada / Key Karaoke: ${next > 0 ? `+${next}` : next} st`);
                        }}
                        className="w-6 h-6 rounded bg-[#1A2434] border border-[#31415A] text-slate-100 hover:border-cyan-400 font-extrabold cursor-pointer"
                        aria-label="Naikkan Nada Key"
                      >
                        +
                      </button>
                    </div>

                    <button
                      type="button"
                      onClick={() => {
                        const next = !karaokeVocalCut;
                        setKaraokeVocalCut(next);
                        pushAction(next ? 'KARAOKE / VOCAL CUT: AKTIF' : 'KARAOKE / VOCAL CUT: MATI');
                      }}
                      className={`flex-1 min-h-[34px] px-2.5 py-1 rounded border font-bold cursor-pointer transition-colors whitespace-nowrap ${
                        karaokeVocalCut
                          ? 'bg-amber-500/25 border-amber-400 text-amber-200'
                          : 'bg-[#121925] border-[#2B394F] text-slate-200 hover:border-amber-400/50'
                      }`}
                    >
                      KARAOKE / VOCAL CUT: {karaokeVocalCut ? 'ON' : 'OFF'}
                    </button>

                    <div className="min-h-[34px] px-2.5 py-1 rounded border border-[#233044] bg-[#0B1018] flex items-center gap-1.5 text-slate-300">
                      <span className="text-slate-400">BGM</span>
                      <span className="text-amber-300 font-bold">{effectiveBgmVolumePct}%</span>
                    </div>
                  </div>
                </div>

                {/* Health Status & Action Ticker */}
                <div className="bg-[#090E16] rounded px-2 py-1 flex items-center gap-2.5 overflow-hidden text-[11px] font-mono">
                  <span
                    className={`font-extrabold whitespace-nowrap shrink-0 ${
                      telemetry.healthStatus === 'OPTIMAL - SUARA JERNIH'
                        ? 'text-emerald-400'
                        : telemetry.healthStatus === 'FEEDBACK DITEKAN'
                          ? 'text-amber-300'
                          : 'text-rose-400'
                    }`}
                  >
                    {telemetry.healthStatus}
                  </span>
                  <div className="flex items-center gap-3 overflow-x-auto whitespace-nowrap text-slate-400">
                    {actionFeed.map((a, i) => (
                      <span key={i} className={i === 0 ? 'text-slate-200' : 'text-slate-500'}>
                        {a}
                      </span>
                    ))}
                  </div>
                </div>
              </div>

              {/* 7 Interactive Rotary DSP Knobs */}
              <div className="hardware-chassis rounded-lg px-2 py-2.5">
                <div className="grid grid-cols-7 gap-1">
                  <RotaryKnob
                    label="GAIN"
                    norm={(inputTrimDb + 24) / 34}
                    readout={`${inputTrimDb >= 0 ? '+' : ''}${inputTrimDb.toFixed(0)}dB`}
                    color="#22D3EE"
                    disabled={controlsLocked}
                    onChange={(n) => setInputTrimDb(Math.round(-24 + n * 34))}
                  />
                  <RotaryKnob
                    label="HPF"
                    norm={(dispHpf - 60) / 80}
                    readout={`${Math.round(dispHpf)}Hz`}
                    color="#10B981"
                    disabled={controlsLocked}
                    onChange={(n) => { setAutopilot(false); setHpfHz(Math.round(60 + n * 80)); }}
                  />
                  <RotaryKnob
                    label="COMP"
                    norm={dispComp}
                    readout={`${Math.round(dispComp * 100)}%`}
                    color="#F59E0B"
                    disabled={controlsLocked}
                    onChange={(n) => { setAutopilot(false); setCompAmount(n); }}
                  />
                  <RotaryKnob
                    label="DE-ESS"
                    norm={dispDeEss}
                    readout={`${Math.round(dispDeEss * 100)}%`}
                    color="#F59E0B"
                    disabled={controlsLocked}
                    onChange={(n) => { setAutopilot(false); setDeEsserAmount(n); }}
                  />
                  <RotaryKnob
                    label="REVERB"
                    norm={dispRev / 0.75}
                    readout={`${Math.round((dispRev / 0.75) * 100)}%`}
                    color="#06B6D4"
                    disabled={controlsLocked}
                    onChange={(n) => { setAutopilot(false); setReverbMix(n * 0.75); }}
                  />
                  <RotaryKnob
                    label="DELAY"
                    norm={dispDel / 0.55}
                    readout={`${Math.round((dispDel / 0.55) * 100)}%`}
                    color="#22D3EE"
                    disabled={controlsLocked}
                    onChange={(n) => { setAutopilot(false); setDelayMix(n * 0.55); }}
                  />
                  <RotaryKnob
                    label="DOUBLER"
                    norm={dispDoubler}
                    readout={doubler ? `${Math.round(dispDoubler * 100)}%` : 'MATI'}
                    color="#8B5CF6"
                    disabled={controlsLocked}
                    onChange={(n) => { setAutopilot(false); setDoubler(n > 0.02); setDoublerAmount(n); }}
                  />
                </div>
              </div>

              {/* Scene Presets + A/B Morph */}
              <div className="hardware-chassis rounded-lg p-2 flex flex-col gap-2">
                <div className="grid grid-cols-4 gap-1.5">
                  {PRESETS.map((preset) => (
                    <HardwareButton
                      key={preset.name}
                      label={preset.shortLabel}
                      active={activePresetName === preset.name}
                      ledColor="#22D3EE"
                      disabled={controlsLocked}
                      onClick={() => handleApplyPreset(preset)}
                    />
                  ))}
                </div>
                <div className="flex items-center gap-2">
                  <HardwareButton
                    label="SET A"
                    active={morphRatio < 0.05}
                    ledColor="#22D3EE"
                    disabled={controlsLocked}
                    onClick={() => {
                      setSceneA({
                        name: activePresetName,
                        shortLabel: 'A',
                        autopilot,
                        doubler,
                        hpfHz,
                        compAmount,
                        deEsserAmount,
                        reverbMix,
                        delayMix,
                        doublerAmount,
                        bpm,
                        eqDb,
                      });
                      setMorphRatio(0);
                      pushAction('Disimpan ke Scene A');
                    }}
                  />
                  <input
                    type="range"
                    min={0}
                    max={1}
                    step={0.01}
                    value={morphRatio}
                    disabled={controlsLocked}
                    onChange={(e) => handleMorphChange(parseFloat(e.target.value))}
                    className="flex-1"
                    aria-label="Geser Morph Scene A ke B"
                  />
                  <HardwareButton
                    label="SET B"
                    active={morphRatio > 0.95}
                    ledColor="#F59E0B"
                    disabled={controlsLocked}
                    onClick={() => {
                      setSceneB({
                        name: activePresetName,
                        shortLabel: 'B',
                        autopilot,
                        doubler,
                        hpfHz,
                        compAmount,
                        deEsserAmount,
                        reverbMix,
                        delayMix,
                        doublerAmount,
                        bpm,
                        eqDb,
                      });
                      setMorphRatio(1);
                      pushAction('Disimpan ke Scene B');
                    }}
                  />
                </div>
              </div>
            </div>

            {/* BAY 2 (2 cols): 4 Physical 3D Vertical Channel Faders + MONITOR MIC Switch & Level */}
            <div className="lg:col-span-2 hardware-chassis rounded-lg p-2.5 flex flex-col gap-2 relative">
              <RackScrews />
              <div className="text-[10px] font-mono font-extrabold text-center text-slate-300 tracking-wider">
                FADERS VOLUME
              </div>

              {/* MONITOR MIC Toggle + Level Control (Independent from BGM) */}
              <div className="oled-bezel rounded-md p-2 flex flex-col gap-1.5">
                <button
                  type="button"
                  disabled={controlsLocked}
                  onClick={handleToggleMicMonitor}
                  className={`w-full min-h-[36px] px-2 py-1.5 rounded border text-[11px] font-mono font-extrabold flex items-center justify-between gap-1.5 cursor-pointer transition-all disabled:opacity-50 ${
                    micMonitorOn
                      ? 'bg-emerald-500/20 border-emerald-400 text-emerald-200'
                      : 'bg-[#111723] border-[#29364C] text-slate-300 hover:border-cyan-400/60'
                  }`}
                >
                  <span className="flex items-center gap-1.5">
                    <Headphones className="w-3.5 h-3.5" />
                    <span>MONITOR MIC</span>
                  </span>
                  <span
                    className={`px-1.5 py-0.5 rounded text-[9px] font-black ${
                      micMonitorOn ? 'bg-emerald-400 text-slate-950' : 'bg-[#1D2738] text-slate-400'
                    }`}
                  >
                    {micMonitorOn ? 'ON' : 'OFF'}
                  </span>
                </button>
                <div className="flex items-center gap-1.5 text-[9px] font-mono">
                  <span className="text-slate-400 shrink-0">HEADSET</span>
                  <input
                    type="range"
                    min={0}
                    max={1.5}
                    step={0.05}
                    value={micMonitorLevel}
                    disabled={controlsLocked}
                    onChange={(e) => setMicMonitorLevel(parseFloat(e.target.value))}
                    aria-label="Level Volume Monitor Mic Headset"
                    className="flex-1 min-w-0"
                  />
                  <span className="text-cyan-300 font-bold w-8 text-right">
                    {Math.round(micMonitorLevel * 100)}%
                  </span>
                </div>
              </div>

              <div className="flex-1 flex items-stretch gap-1 min-h-[330px]">
                <div className="flex flex-col justify-between py-12 text-[9px] font-mono text-slate-500 text-right pr-0.5 select-none">
                  {FADER_DB_SCALE.map((m) => (
                    <span key={m} className={m === '0' ? 'text-cyan-300 font-bold' : ''}>
                      {m}
                    </span>
                  ))}
                </div>
                <HardwareFader
                  label="MIC"
                  norm={micNorm}
                  pctReadout={`${Math.round(micNorm * 100)}%`}
                  dbReadout={`${inputTrimDb >= 0 ? '+' : ''}${inputTrimDb.toFixed(0)}dB`}
                  color="#22D3EE"
                  disabled={controlsLocked}
                  onChange={(n) => setInputTrimDb(Math.round(-24 + n * 34))}
                  onStep={(delta) => {
                    const nextDb = Math.max(-24, Math.min(10, inputTrimDb + delta * 2));
                    setInputTrimDb(nextDb);
                  }}
                />
                <HardwareFader
                  label="FX"
                  norm={fxNorm}
                  pctReadout={`${Math.round(fxNorm * 100)}%`}
                  dbReadout={normToGainDbLabel(fxNorm)}
                  color="#8B5CF6"
                  disabled={controlsLocked}
                  onChange={(n) => {
                    setAutopilot(false);
                    setReverbMix(n * 0.75);
                  }}
                  onStep={(delta) => {
                    setAutopilot(false);
                    const nextNorm = Math.max(0, Math.min(1, fxNorm + delta * 0.05));
                    setReverbMix(nextNorm * 0.75);
                  }}
                />
                <HardwareFader
                  label="BGM"
                  norm={bgmNorm}
                  pctReadout={`${Math.round(bgmNorm * 100)}%`}
                  dbReadout={normToGainDbLabel(bgmNorm)}
                  color="#F59E0B"
                  disabled={controlsLocked}
                  onChange={(n) => setSbMasterGain(n * 1.25)}
                  onStep={(delta) => {
                    const nextNorm = Math.max(0, Math.min(1, bgmNorm + delta * 0.05));
                    setSbMasterGain(nextNorm * 1.25);
                  }}
                />
                <HardwareFader
                  label="MST"
                  norm={mstNorm}
                  pctReadout={`${Math.round(mstNorm * 100)}%`}
                  dbReadout={normToGainDbLabel(mstNorm)}
                  color="#10B981"
                  disabled={controlsLocked}
                  onChange={(n) => setMasterGain(n * 1.35)}
                  onStep={(delta) => {
                    const nextNorm = Math.max(0, Math.min(1, mstNorm + delta * 0.05));
                    setMasterGain(nextNorm * 1.35);
                  }}
                />
              </div>
            </div>

            {/* BAY 3 (2 cols): Segmented LED VU Ladder Meters + LUFS */}
            <div className="lg:col-span-2 hardware-chassis rounded-lg p-2.5 flex flex-col justify-between gap-2 relative">
              <RackScrews />
              <div className="text-[10px] font-mono font-extrabold text-center text-slate-300 tracking-wider">
                METER VU / LUFS
              </div>

              <div className="flex-1 bg-[#06080C] border border-[#1E2634] rounded p-2 grid grid-cols-4 gap-1.5 min-h-[260px]">
                <SegmentedLedMeter
                  label="IN"
                  value={telemetry.inputPeakDbfs.toFixed(0)}
                  norm={(telemetry.inputPeakDbfs + 60) / 60}
                />
                <SegmentedLedMeter
                  label="OUT"
                  value={telemetry.outputPeakDbfs.toFixed(0)}
                  norm={(telemetry.outputPeakDbfs + 60) / 60}
                />
                <SegmentedLedMeter
                  label="GR"
                  value={telemetry.compGrDb.toFixed(0)}
                  norm={Math.abs(telemetry.compGrDb) / 18}
                  amberOnly
                  topDown
                />
                <SegmentedLufsLedMeter
                  shortLufs={telemetry.shortLufs}
                  integLufs={telemetry.integratedLufs}
                />
              </div>

              <div className="oled-bezel rounded p-2 text-[10px] font-mono space-y-1">
                <div className="flex justify-between">
                  <span className="text-slate-500">SHORT LUFS</span>
                  <span className="text-cyan-300 font-bold">{telemetry.shortLufs.toFixed(1)}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-500">INTEG LUFS</span>
                  <span className="text-emerald-400 font-bold">{telemetry.integratedLufs.toFixed(1)}</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-500">DE-ESSER</span>
                  <span className="text-amber-300">{telemetry.deEsserGrDb.toFixed(1)}dB</span>
                </div>
                <div className="flex justify-between">
                  <span className="text-slate-500">AGC GAIN</span>
                  <span className="text-slate-300">+{telemetry.agcGainDb.toFixed(1)}dB</span>
                </div>
              </div>
            </div>

            {/* BAY 4 (3 cols): 8-Pad Backlit Soundboard + Hardware Master Transport */}
            <div className="lg:col-span-3 flex flex-col gap-2">
              <div className="flex-1 hardware-chassis rounded-lg p-2.5 flex flex-col gap-2 relative">
                <RackScrews />
                <div className="flex items-center justify-between gap-2 pl-2 pr-1">
                  <span className="text-[10px] font-mono font-extrabold text-slate-200 tracking-wider">
                    8-PAD SFX DECK
                  </span>
                  <HardwareButton
                    label="FADE OUT"
                    active={playingMask !== 0}
                    ledColor="#F59E0B"
                    disabled={controlsLocked}
                    onClick={() => engineRef.current?.fadeOutAllPads()}
                  />
                </div>

                <div className="flex-1 grid grid-cols-2 gap-1.5">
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
                          borderColor: active ? pad.color : `${pad.color}70`,
                          background: active
                            ? `linear-gradient(180deg, ${pad.color}55 0%, ${pad.color}25 100%)`
                            : 'linear-gradient(180deg, #232A38 0%, #151A24 100%)',
                        }}
                        className="rounded-md border p-2 flex flex-col justify-between cursor-pointer select-none min-h-[60px] transition-transform active:scale-[0.98]"
                      >
                        <div className="flex items-center justify-between">
                          <div className="flex items-center gap-1.5">
                            <span style={{ backgroundColor: pad.color }} className="w-2.5 h-0.5 rounded-full" />
                            <span style={{ color: pad.color }} className="text-[9px] font-mono font-bold">
                              P{pad.index + 1}
                            </span>
                          </div>
                          <div className="flex items-center gap-1">
                            <button
                              type="button"
                              onClick={(e) => { e.stopPropagation(); handleTogglePadLoop(pad.index); }}
                              title="Ulangi (Loop)"
                              className={`p-0.5 rounded cursor-pointer ${pad.loop ? 'text-cyan-300' : 'text-slate-500 hover:text-slate-300'}`}
                            >
                              <Repeat className="w-3 h-3" />
                            </button>
                            <button
                              type="button"
                              onClick={(e) => { e.stopPropagation(); handleImportPadClick(pad.index); }}
                              title="Impor Audio MP3/WAV ke Pad"
                              className="p-0.5 rounded text-cyan-300/80 hover:text-cyan-200 cursor-pointer"
                            >
                              <PadTrackImportIcon className="w-3.5 h-3.5" />
                            </button>
                          </div>
                        </div>
                        <div className="text-[11px] font-bold text-slate-100 truncate">{pad.label}</div>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Hardware Transport & Recorder Deck */}
              <div className="hardware-chassis rounded-lg p-2.5 flex flex-col gap-2 relative">
                <RackScrews />
                <div className="grid grid-cols-3 gap-1.5">
                  <HardwareButton
                    label="HOST DRY"
                    active={activePresetName === 'Host Talk Dry' && !autopilot}
                    ledColor="#10B981"
                    disabled={controlsLocked}
                    onClick={handleToggleHostDry}
                  />
                  <HardwareButton
                    label="DOUBLER"
                    active={doubler}
                    ledColor="#8B5CF6"
                    disabled={controlsLocked}
                    onClick={() => !controlsLocked && setDoubler((v) => !v)}
                  />
                  <HardwareButton
                    label={`TAP ${bpm}`}
                    active={false}
                    ledColor="#22D3EE"
                    disabled={controlsLocked}
                    onClick={handleTapTempo}
                  />
                </div>

                <div className="grid grid-cols-3 gap-1.5 items-end">
                  <div className="flex flex-col gap-1">
                    <div className="flex justify-between text-[9px] font-mono">
                      <button
                        onClick={() => !isRecording && setRecFormat((f) => (f === 'WAV' ? 'M4A' : 'WAV'))}
                        className="text-slate-400 hover:text-slate-200 cursor-pointer"
                      >
                        {recFormat === 'WAV' ? '24b WAV' : 'AAC M4A'}
                      </button>
                      <span className={isRecording ? 'text-rose-400 font-bold' : 'text-slate-300'}>
                        {String(Math.floor(recSeconds / 60)).padStart(2, '0')}:{String(recSeconds % 60).padStart(2, '0')}
                      </span>
                    </div>
                    <HardwareButton
                      label={isRecording ? 'STOP' : 'REC'}
                      active={isRecording}
                      ledColor="#EF4444"
                      disabled={controlsLocked}
                      onClick={handleToggleRecording}
                      icon={isRecording ? <Square className="w-3 h-3 fill-current" /> : <Radio className="w-3 h-3" />}
                    />
                  </div>

                  <HardwareButton
                    label={`FILES (${recordings.length})`}
                    active={playingRecId !== null}
                    ledColor="#22D3EE"
                    onClick={() => setRecordingsOpen(true)}
                    icon={<StudioVaultIcon className="w-3.5 h-3.5" />}
                  />

                  <HardwareButton
                    label={vocalMute ? 'MUTE ON' : 'MUTE'}
                    active={vocalMute}
                    ledColor="#EF4444"
                    disabled={controlsLocked}
                    onClick={() => {
                      const next = !vocalMute;
                      setVocalMute(next);
                      pushAction(next ? 'Saluran Vokal DI-MUTE' : 'Saluran Vokal AKTIF');
                    }}
                    icon={<MicOff className="w-3 h-3" />}
                  />
                </div>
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
                  className={`px-2.5 py-1 rounded text-xs font-medium whitespace-nowrap cursor-pointer ${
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
                  className={`w-full text-left px-3 py-2 rounded-md text-xs font-mono transition-colors cursor-pointer ${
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
                className="px-3 py-1 rounded bg-[#161C27] border border-[#263144] text-xs font-medium text-slate-200 flex items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
              >
                {copiedPath === selectedFile.path ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                <span>{copiedPath === selectedFile.path ? 'Disalin' : 'Salin File'}</span>
              </button>
            </div>
            <pre className="flex-1 overflow-auto p-4 text-xs font-mono text-slate-200 leading-relaxed bg-[#07090D]">
              {selectedFile.content}
            </pre>
          </section>
        </main>
      )}

      {/* Bluetooth Speaker Control Modal */}
      {bluetoothModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div className="hardware-chassis rounded-xl max-w-lg w-full p-5 space-y-4 max-h-[90vh] overflow-y-auto">
            <div className="flex items-center justify-between gap-3">
              <div className="flex items-center gap-2">
                <Speaker className="w-5 h-5 text-cyan-300" />
                <h2 className="text-sm font-extrabold font-mono text-slate-100">
                  KONEKSI BLUETOOTH SPEAKER AKTIF
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setBluetoothModalOpen(false)}
                className="text-slate-400 hover:text-white cursor-pointer"
                aria-label="Tutup panel Bluetooth"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {/* Live Connection Status Card */}
            <div className="oled-bezel rounded-lg p-3 flex items-center justify-between gap-3">
              <div className="min-w-0">
                <div className="text-[10px] font-mono text-slate-400 uppercase">Status Koneksi</div>
                <div className="text-sm font-bold text-slate-100 truncate mt-0.5">
                  {anyBluetoothOrExternal ? btHeaderLabel : 'Belum Terhubung ke Speaker Bluetooth'}
                </div>
                <div
                  className={`text-xs font-mono mt-0.5 ${
                    anyBluetoothOrExternal ? 'text-emerald-400' : 'text-amber-300'
                  }`}
                >
                  {anyBluetoothOrExternal ? '● Tersambung' : '○ Terputus'}
                </div>
              </div>

              <div className="flex items-center gap-2 shrink-0">
                {btConnected ? (
                  <button
                    type="button"
                    onClick={handleDisconnectBluetooth}
                    className="min-h-[40px] px-3 py-2 rounded-md bg-rose-500/20 border border-rose-500/50 text-rose-200 hover:bg-rose-500/30 text-xs font-bold flex items-center gap-1.5 cursor-pointer"
                  >
                    <BluetoothOff className="w-3.5 h-3.5" />
                    <span>Putuskan</span>
                  </button>
                ) : (
                  <button
                    type="button"
                    disabled={btScanning}
                    onClick={handleScanBluetoothSpeaker}
                    className="min-h-[40px] px-3.5 py-2 rounded-md bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-extrabold flex items-center gap-1.5 disabled:opacity-60 cursor-pointer"
                  >
                    <Bluetooth className="w-3.5 h-3.5" />
                    <span>{btScanning ? 'Memindai...' : 'Pindai & Sambungkan'}</span>
                  </button>
                )}
              </div>
            </div>

            {btStatusNote && (
              <div className="text-xs text-slate-200 bg-[#0B121D] border border-cyan-500/35 rounded-lg p-3 leading-relaxed">
                {btStatusNote}
              </div>
            )}

            {/* Audio Output Sink Routing (A2DP Paired Speakers) */}
            <div className="space-y-2">
              <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-1.5 text-xs font-bold text-slate-200">
                  <Volume2 className="w-4 h-4 text-emerald-400" />
                  <span>Pilih Output Speaker (Audio A2DP / Kabel)</span>
                </div>
                <button
                  type="button"
                  onClick={refreshAudioOutputs}
                  className="px-2.5 py-1 rounded bg-[#161D2B] border border-[#2B394F] text-[11px] font-semibold text-slate-200 hover:border-cyan-400/50 flex items-center gap-1 cursor-pointer"
                >
                  <RefreshCw className="w-3 h-3" />
                  <span>Segarkan</span>
                </button>
              </div>

              {!sinkSupported ? (
                <p className="text-xs text-slate-400 bg-[#0B0F17] border border-[#1E2838] rounded p-2.5">
                  Browser ini mengarahkan suara langsung melalui output default sistem operasi. Sambungkan speaker aktif via Bluetooth perangkat untuk memutar audio.
                </p>
              ) : audioOutputs.length === 0 ? (
                <p className="text-xs text-slate-400 bg-[#0B0F17] border border-[#1E2838] rounded p-2.5">
                  Belum ada daftar output terdeteksi. Aktifkan mikrofon sekali atau klik <strong>Segarkan</strong> setelah speaker Bluetooth dipasangkan di sistem.
                </p>
              ) : (
                <div className="space-y-1.5 max-h-40 overflow-y-auto pr-1">
                  {audioOutputs.map((dev, idx) => {
                    const label = dev.label || (dev.deviceId === 'default' ? 'Speaker Default Sistem' : `Output Audio #${idx + 1}`);
                    const selected = selectedSinkId === dev.deviceId;
                    return (
                      <button
                        key={dev.deviceId || idx}
                        type="button"
                        onClick={() => handleSelectAudioOutput(dev.deviceId, label)}
                        className={`w-full min-h-[40px] px-3 py-2 rounded-md border text-left text-xs flex items-center justify-between gap-2 cursor-pointer ${
                          selected
                            ? 'bg-emerald-500/15 border-emerald-400/60 text-emerald-200 font-bold'
                            : 'bg-[#101622] border-[#253145] text-slate-300 hover:border-cyan-400/40'
                        }`}
                      >
                        <span className="truncate">{label}</span>
                        {selected && <Check className="w-4 h-4 text-emerald-400 shrink-0" />}
                      </button>
                    );
                  })}
                </div>
              )}
            </div>

            {/* Quick Bluetooth Guide Toggle */}
            <div className="border-t border-[#232D3F] pt-3 space-y-2">
              <button
                type="button"
                onClick={() => setBtGuideOpen((v) => !v)}
                className="w-full min-h-[38px] px-3 py-1.5 rounded-md bg-[#121824] border border-[#28354B] text-xs font-semibold text-cyan-300 hover:border-cyan-400/60 flex items-center justify-between cursor-pointer"
              >
                <span className="flex items-center gap-1.5">
                  <HelpCircle className="w-3.5 h-3.5" />
                  <span>Panduan Singkat Sambungkan Speaker Aktif</span>
                </span>
                <span className="font-mono text-[10px] text-slate-400">{btGuideOpen ? 'TUTUP' : 'BUKA'}</span>
              </button>

              {btGuideOpen && (
                <ol className="text-xs text-slate-300 bg-[#080C13] border border-[#1E2738] rounded-lg p-3 space-y-1.5 list-decimal list-inside leading-relaxed">
                  <li>
                    Nyalakan speaker aktif Anda dan aktifkan mode <strong>Pairing Bluetooth</strong> hingga lampu indikator berkedip.
                  </li>
                  <li>
                    Klik <strong>Pindai &amp; Sambungkan</strong> untuk koneksi Web Bluetooth langsung pada browser yang mendukung (Chrome/Edge).
                  </li>
                  <li>
                    Untuk speaker stereo A2DP, pasangkan terlebih dahulu lewat <strong>Pengaturan Bluetooth</strong> di HP atau komputer, lalu klik <strong>Segarkan</strong> dan pilih nama speaker pada daftar <strong>Output Speaker</strong> di atas.
                  </li>
                </ol>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Manual Override Modal */}
      {manualOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div className="hardware-chassis rounded-xl max-w-2xl w-full p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-bold text-slate-100">Panel Override DSP Manual · {ownerName}</h2>
              <button onClick={() => setManualOpen(false)} className="text-slate-400 hover:text-white cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs">
              <div className="space-y-3">
                <label className="block">
                  <div className="flex justify-between mb-1 font-mono">
                    <span className="text-slate-400">Filter HPF</span>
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
                    <span className="text-slate-400">Level Reverb</span>
                    <span className="text-cyan-300">{Math.round((reverbMix / 0.75) * 100)}%</span>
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
                    <span className="text-slate-400">Tempo Delay</span>
                    <span className="text-cyan-300">{Math.round((delayMix / 0.55) * 100)}%</span>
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

      {/* Session Recordings Modal */}
      {recordingsOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div className="hardware-chassis rounded-xl max-w-xl w-full p-5 space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="text-sm font-extrabold font-mono text-slate-100">
                  REKAMAN SESI (48kHz)
                </h2>
                {playingRecId && (
                  <p className="text-[11px] font-mono text-amber-300 mt-0.5">
                    PEMUTARAN AKTIF · MONITORING MIC OTOMATIS MUTE
                  </p>
                )}
              </div>
              <button onClick={() => setRecordingsOpen(false)} className="text-slate-400 hover:text-white cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
              {recordings.length === 0 ? (
                <p className="text-xs text-slate-400 py-4">
                  Belum ada rekaman. Tekan tombol REC pada konsol untuk merekam audio 48kHz.
                </p>
              ) : (
                recordings.map((rec) => {
                  const playing = playingRecId === rec.id;
                  return (
                    <div
                      key={rec.id}
                      className={`rounded-lg border p-2.5 space-y-2 ${
                        playing
                          ? 'bg-[#0E232B] border-cyan-400'
                          : 'bg-[#121721] border-[#253042]'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <button
                          onClick={() => handleTogglePlayRecording(rec)}
                          className={`p-1.5 rounded border cursor-pointer ${
                            playing
                              ? 'bg-amber-500/20 border-amber-400 text-amber-300'
                              : 'bg-emerald-500/15 border-emerald-500/40 text-emerald-300'
                          }`}
                          title={playing ? 'Hentikan' : 'Putar'}
                        >
                          {playing ? <Square className="w-3.5 h-3.5 fill-current" /> : <Play className="w-3.5 h-3.5 fill-current" />}
                        </button>

                        <div className="flex-1 min-w-0">
                          <div className="text-xs font-bold text-slate-100 truncate">{rec.name}</div>
                          <div className="text-[10px] font-mono text-slate-400 truncate">
                            {rec.formatLabel} · {rec.sizeKb} KB · {rec.dateLabel} · Music/VocalCore
                          </div>
                        </div>

                        <a
                          href={rec.blobUrl}
                          download={rec.name}
                          className="p-1.5 rounded bg-[#18202E] border border-[#2B374C] text-emerald-300 hover:border-emerald-400"
                          title="Unduh WAV"
                        >
                          <Download className="w-3.5 h-3.5" />
                        </a>

                        <button
                          onClick={() => handleShareRecording(rec)}
                          className="p-1.5 rounded bg-[#18202E] border border-[#2B374C] text-cyan-300 hover:border-cyan-400 cursor-pointer"
                          title="Bagikan"
                        >
                          <Share2 className="w-3.5 h-3.5" />
                        </button>

                        <button
                          onClick={() => {
                            if (playing) handleStopPlayback();
                            setRecordings((prev) => prev.filter((x) => x.id !== rec.id));
                          }}
                          className="p-1.5 rounded bg-[#26141A] border border-rose-500/40 text-rose-400 hover:bg-rose-500/20 cursor-pointer"
                          title="Hapus"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>

                      {playing && (
                        <div className="w-full h-1 bg-[#07090D] rounded overflow-hidden">
                          <div
                            style={{ width: `${Math.round(playbackProgress * 100)}%` }}
                            className="h-full bg-cyan-400 transition-all duration-75"
                          />
                        </div>
                      )}
                    </div>
                  );
                })
              )}
            </div>
          </div>
        </div>
      )}

      {/* Owner Name Customization Dialog */}
      {renameOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
          <div className="hardware-chassis rounded-xl max-w-md w-full p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-extrabold font-mono text-amber-300">
                UBAH NAMA PEMILIK / STUDIO
              </h2>
              <button onClick={() => setRenameOpen(false)} className="text-slate-400 hover:text-white cursor-pointer">
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="text-xs text-slate-400">
              Memperbarui plat nama emas pada konsol dan tersimpan otomatis di browser.
            </p>
            <input
              type="text"
              maxLength={24}
              value={renameDraft}
              onChange={(e) => setRenameDraft(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter') handleSaveOwnerName(renameDraft);
              }}
              placeholder="Iis Ndu"
              className="w-full px-3 py-2 rounded bg-[#07090D] border border-amber-300/50 text-sm text-slate-100 focus:outline-none focus:border-cyan-400"
            />
            <div className="flex items-center justify-end gap-2">
              <button
                type="button"
                onClick={() => handleSaveOwnerName('Iis Ndu')}
                className="px-3 py-1.5 rounded text-xs text-slate-300 hover:text-white cursor-pointer"
              >
                Reset (Iis Ndu)
              </button>
              <button
                type="button"
                onClick={() => setRenameOpen(false)}
                className="px-3 py-1.5 rounded text-xs text-slate-400 hover:text-slate-200 cursor-pointer"
              >
                Batal
              </button>
              <button
                type="button"
                onClick={() => handleSaveOwnerName(renameDraft)}
                className="px-4 py-1.5 rounded bg-amber-400 text-slate-950 text-xs font-extrabold cursor-pointer"
              >
                Simpan Nama
              </button>
            </div>
          </div>
        </div>
      )}
      {/* In-App Karaoke Theater Fullscreen Overlay */}
      {karaokeTheaterOpen && resolvedYtId && (
        <div className="fixed inset-0 z-50 bg-[#04060B]/95 flex flex-col p-3 sm:p-5 gap-3">
          <div className="flex flex-wrap items-center justify-between gap-2 hardware-chassis rounded-lg px-3 py-2">
            <div className="flex items-center gap-2">
              <VocalCoreLogoIcon className="w-6 h-6" />
              <span className="text-xs sm:text-sm font-extrabold font-mono text-slate-100">
                KARAOKE YOUTUBE · MODE TEATER
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-2 text-xs font-mono">
              <a
                href={`https://www.youtube.com/watch?v=${resolvedYtId}`}
                target="_blank"
                rel="noopener noreferrer"
                className="px-3 py-1.5 rounded bg-gradient-to-r from-violet-500 to-cyan-500 text-slate-950 font-extrabold flex items-center gap-1.5 hover:brightness-110"
              >
                <ExternalLink className="w-3.5 h-3.5" />
                <span>BUKA DI YOUTUBE</span>
              </a>
              <button
                type="button"
                onClick={() => setKaraokeTheaterOpen(false)}
                className="px-3 py-1.5 rounded bg-[#18202F] border border-[#2F3E58] text-slate-100 hover:border-rose-400/70 flex items-center gap-1 cursor-pointer"
              >
                <X className="w-4 h-4" />
                <span>TUTUP</span>
              </button>
            </div>
          </div>

          <div className="flex-1 bg-black border border-[#223047] rounded-xl overflow-hidden">
            <iframe
              ref={ytTheaterIframeRef}
              title="Pemutar Karaoke YouTube Mode Teater"
              src={`https://www.youtube.com/embed/${resolvedYtId}?autoplay=1&rel=0&modestbranding=1&enablejsapi=1&origin=${encodeURIComponent(window.location.origin)}`}
              allow="autoplay; encrypted-media; fullscreen; picture-in-picture"
              allowFullScreen
              className="w-full h-full border-0"
            />
          </div>

          <div className="hardware-chassis rounded-lg px-3 py-2 flex flex-wrap items-center justify-between gap-2 text-xs font-mono">
            <div className="flex items-center gap-2">
              <span className="text-slate-400">KEY NADA:</span>
              <button
                type="button"
                onClick={() => setKaraokeKeySemitones((k) => Math.max(-6, k - 1))}
                className="w-7 h-7 rounded bg-[#182234] border border-[#31415A] text-white font-black cursor-pointer"
              >
                -
              </button>
              <span className="min-w-[32px] text-center text-cyan-300 font-bold">
                {karaokeKeySemitones > 0 ? `+${karaokeKeySemitones}` : karaokeKeySemitones} st
              </span>
              <button
                type="button"
                onClick={() => setKaraokeKeySemitones((k) => Math.min(6, k + 1))}
                className="w-7 h-7 rounded bg-[#182234] border border-[#31415A] text-white font-black cursor-pointer"
              >
                +
              </button>
            </div>

            <button
              type="button"
              onClick={() => setKaraokeVocalCut((v) => !v)}
              className={`px-3 py-1.5 rounded border font-bold cursor-pointer ${
                karaokeVocalCut
                  ? 'bg-amber-500/25 border-amber-400 text-amber-200'
                  : 'bg-[#121925] border-[#2B394F] text-slate-200'
              }`}
            >
              KARAOKE / VOCAL CUT: {karaokeVocalCut ? 'ON' : 'OFF'}
            </button>

            <div className="flex items-center gap-2">
              <span className="text-amber-300 font-bold">BGM {effectiveBgmVolumePct}%</span>
              <button
                type="button"
                onClick={() => setSbMasterGain((g) => Math.max(0, g - 0.0625))}
                className="w-7 h-7 rounded bg-[#182234] border border-amber-400/50 text-white font-black cursor-pointer"
              >
                -
              </button>
              <button
                type="button"
                onClick={() => setSbMasterGain((g) => Math.min(1.25, g + 0.0625))}
                className="w-7 h-7 rounded bg-[#182234] border border-amber-400/50 text-white font-black cursor-pointer"
              >
                +
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function VocalCoreLogoIcon({ className = 'w-7 h-7' }: { className?: string }) {
  return (
    <svg viewBox="0 0 48 48" fill="none" className={className} aria-hidden="true">
      <defs>
        <linearGradient id="vcLogoGrad" x1="4" y1="4" x2="44" y2="44" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#22D3EE" />
          <stop offset="55%" stopColor="#6366F1" />
          <stop offset="100%" stopColor="#A855F7" />
        </linearGradient>
      </defs>
      <rect x="2" y="2" width="44" height="44" rx="11" fill="#0B101B" stroke="url(#vcLogoGrad)" strokeWidth="2.4" />
      <path d="M9 36 H39" stroke="#1E293B" strokeWidth="1.5" strokeLinecap="round" />
      <rect x="10" y="20" width="4" height="13" rx="2" fill="#22D3EE" />
      <rect x="16.5" y="13" width="4" height="20" rx="2" fill="url(#vcLogoGrad)" />
      <rect x="23" y="9" width="4" height="26" rx="2" fill="#22D3EE" />
      <rect x="29.5" y="14" width="4" height="19" rx="2" fill="url(#vcLogoGrad)" />
      <rect x="36" y="21" width="3.5" height="12" rx="1.75" fill="#A855F7" />
      <circle cx="25" cy="39.5" r="1.7" fill="#22D3EE" />
    </svg>
  );
}

function StudioVaultIcon({ className = 'w-3.5 h-3.5' }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
      <defs>
        <linearGradient id="vcVaultGrad" x1="2" y1="3" x2="22" y2="21" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#22D3EE" />
          <stop offset="100%" stopColor="#A855F7" />
        </linearGradient>
      </defs>
      <rect x="2.5" y="4" width="19" height="16" rx="3.5" fill="#0D1524" stroke="url(#vcVaultGrad)" strokeWidth="1.8" />
      <path d="M2.5 9.2 H21.5" stroke="url(#vcVaultGrad)" strokeWidth="1.3" />
      <rect x="6" y="12" width="2" height="5" rx="1" fill="#22D3EE" />
      <rect x="10" y="11" width="2" height="6.5" rx="1" fill="#6366F1" />
      <rect x="14" y="12.5" width="2" height="4.5" rx="1" fill="#A855F7" />
      <circle cx="18" cy="6.6" r="1" fill="#22D3EE" />
    </svg>
  );
}

function PadTrackImportIcon({ className = 'w-3.5 h-3.5' }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" fill="none" className={className} aria-hidden="true">
      <rect x="3" y="4" width="18" height="16" rx="3" fill="#0D1422" stroke="#22D3EE" strokeWidth="1.6" />
      <path d="M7.5 14 V10 M11 16 V8 M14.5 14.5 V9.5 M17.5 13 V11" stroke="#A855F7" strokeWidth="1.8" strokeLinecap="round" />
    </svg>
  );
}

function HardwareRockerSwitch({
  label,
  isOn,
  onColor,
  offColor,
  disabled = false,
  onToggle,
}: {
  label: string;
  isOn: boolean;
  onColor: string;
  offColor: string;
  disabled?: boolean;
  onToggle: () => void;
}) {
  const activeColor = isOn ? onColor : offColor;
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onToggle}
      style={{ borderColor: `${activeColor}99` }}
      className="px-2 py-1 rounded border bg-[#080B10] flex items-center gap-1.5 transition-all active:scale-[0.98] disabled:opacity-50 cursor-pointer"
    >
      <span
        style={{ backgroundColor: activeColor, boxShadow: `0 0 6px ${activeColor}` }}
        className="w-2 h-2 rounded-full shrink-0"
      />
      <div className="flex flex-col items-start leading-none">
        <span className="text-[8px] font-mono font-bold text-slate-400">{label}</span>
        <span style={{ color: activeColor }} className="text-[10px] font-mono font-black">
          {isOn ? 'ON' : 'OFF'}
        </span>
      </div>
      <div className="w-6 h-4 rounded bg-[#05070A] border border-[#2B3548] p-0.5 flex items-center">
        <div
          style={{
            marginLeft: isOn ? 'auto' : '0',
            borderColor: isOn ? `${activeColor}99` : '#475569',
          }}
          className={`w-2.5 h-full rounded-[2px] border ${
            isOn ? 'bg-gradient-to-b from-[#6B7B93] to-[#394456]' : 'bg-gradient-to-b from-[#475264] to-[#222834]'
          }`}
        />
      </div>
    </button>
  );
}

function RackScrews() {
  return (
    <>
      <span className="absolute top-1 left-1 w-1.5 h-1.5 rounded-full bg-[#475569] border border-[#05070A] pointer-events-none" />
      <span className="absolute top-1 right-1 w-1.5 h-1.5 rounded-full bg-[#475569] border border-[#05070A] pointer-events-none" />
      <span className="absolute bottom-1 left-1 w-1.5 h-1.5 rounded-full bg-[#475569] border border-[#05070A] pointer-events-none" />
      <span className="absolute bottom-1 right-1 w-1.5 h-1.5 rounded-full bg-[#475569] border border-[#05070A] pointer-events-none" />
    </>
  );
}

function HardwareButton({
  label,
  active,
  ledColor,
  disabled = false,
  onClick,
  icon,
}: {
  label: string;
  active: boolean;
  ledColor: string;
  disabled?: boolean;
  onClick: () => void;
  icon?: React.ReactNode;
}) {
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={onClick}
      style={{
        borderColor: active ? ledColor : '#333D4F',
        background: active
          ? `linear-gradient(180deg, ${ledColor}40 0%, ${ledColor}20 100%)`
          : 'linear-gradient(180deg, #283040 0%, #171C26 100%)',
      }}
      className="px-2 py-1 rounded border flex flex-col items-center justify-center gap-1 transition-all active:scale-[0.98] disabled:opacity-50 cursor-pointer"
    >
      <span
        style={{ backgroundColor: active ? ledColor : '#333D4F' }}
        className="w-3/5 h-0.5 rounded-full"
      />
      <span className="flex items-center gap-1 text-[10px] font-mono font-extrabold text-slate-100 whitespace-nowrap">
        {icon}
        <span>{label}</span>
      </span>
    </button>
  );
}

function RotaryKnob({
  label,
  norm,
  readout,
  color,
  disabled,
  onChange,
}: {
  label: string;
  norm: number;
  readout: string;
  color: string;
  disabled?: boolean;
  onChange: (nextNorm: number) => void;
}) {
  const clamped = Math.max(0, Math.min(1, norm));
  const dragRef = useRef<{ startY: number; startVal: number } | null>(null);

  const handlePointerDown = (e: React.PointerEvent<HTMLDivElement>) => {
    if (disabled) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    dragRef.current = { startY: e.clientY, startVal: clamped };
  };

  const handlePointerMove = (e: React.PointerEvent<HTMLDivElement>) => {
    if (!dragRef.current || disabled) return;
    const dy = dragRef.current.startY - e.clientY;
    onChange(Math.max(0, Math.min(1, dragRef.current.startVal + dy / 110)));
  };

  const handlePointerUp = () => {
    dragRef.current = null;
  };

  const angleDeg = -135 + clamped * 270;
  const radius = 15;
  const circumference = 2 * Math.PI * radius;
  const arcLen = circumference * 0.75 * clamped;

  return (
    <div className="flex flex-col items-center gap-1 select-none">
      <span className="text-[9px] font-mono font-bold text-slate-400">{label}</span>
      <div
        onPointerDown={handlePointerDown}
        onPointerMove={handlePointerMove}
        onPointerUp={handlePointerUp}
        onPointerCancel={handlePointerUp}
        className="relative w-10 h-10 flex items-center justify-center cursor-ns-resize touch-none"
        title="Geser atas/bawah untuk mengatur"
      >
        <svg viewBox="0 0 40 40" className="w-10 h-10 -rotate-[225deg]">
          <circle
            cx="20"
            cy="20"
            r={radius}
            fill="none"
            stroke="#0A0D13"
            strokeWidth="3.2"
            strokeDasharray={`${circumference * 0.75} ${circumference}`}
            strokeLinecap="round"
          />
          <circle
            cx="20"
            cy="20"
            r={radius}
            fill="none"
            stroke={color}
            strokeWidth="3.2"
            strokeDasharray={`${arcLen} ${circumference}`}
            strokeLinecap="round"
          />
        </svg>
        <div
          style={{ transform: `rotate(${angleDeg}deg)` }}
          className="absolute w-6 h-6 rounded-full bg-gradient-to-b from-[#434D60] to-[#1B212D] border border-[#64748B]/60 shadow-md flex items-start justify-center pt-0.5"
        >
          <span className="w-0.5 h-2 rounded-full bg-white" />
        </div>
      </div>
      <span className="text-[9px] font-mono font-bold text-slate-200">{readout}</span>
    </div>
  );
}

function HardwareFader({
  label,
  norm,
  pctReadout,
  dbReadout,
  color,
  disabled,
  onChange,
  onStep,
}: {
  label: string;
  norm: number;
  pctReadout: string;
  dbReadout: string;
  color: string;
  disabled?: boolean;
  onChange: (nextNorm: number) => void;
  onStep: (delta: -1 | 1) => void;
}) {
  const clamped = Math.max(0, Math.min(1, norm));
  const trackRef = useRef<HTMLDivElement | null>(null);

  const updateFromClientY = (clientY: number) => {
    const el = trackRef.current;
    if (!el || disabled) return;
    const rect = el.getBoundingClientRect();
    const rel = 1 - (clientY - rect.top) / Math.max(1, rect.height);
    onChange(Math.max(0, Math.min(1, rel)));
  };

  return (
    <div className="flex-1 flex flex-col items-center gap-1 select-none min-w-0">
      <span style={{ color }} className="text-[10px] font-mono font-extrabold">
        {label}
      </span>

      <button
        type="button"
        disabled={disabled}
        onClick={() => onStep(1)}
        aria-label={`Naikkan volume ${label}`}
        title={`Naikkan ${label} (+)`}
        style={{ borderColor: `${color}80` }}
        className="w-full max-w-[44px] h-8 rounded bg-gradient-to-b from-[#2E384D] to-[#171E2B] border hover:brightness-125 text-white text-sm font-mono font-black flex items-center justify-center active:scale-95 disabled:opacity-40 cursor-pointer shadow"
      >
        +
      </button>

      <div
        ref={trackRef}
        onPointerDown={(e) => {
          e.currentTarget.setPointerCapture(e.pointerId);
          updateFromClientY(e.clientY);
        }}
        onPointerMove={(e) => {
          if (e.buttons === 1) updateFromClientY(e.clientY);
        }}
        className="flex-1 w-full relative flex justify-center cursor-ns-resize touch-none py-2 min-h-[175px]"
      >
        <div className="w-1.5 h-full rounded bg-[#05070A] border border-[#1E2634] relative overflow-hidden">
          <div
            style={{ height: `${clamped * 100}%`, backgroundColor: `${color}80` }}
            className="absolute bottom-0 left-0 right-0"
          />
        </div>
        <div
          style={{ bottom: `calc(${clamped * 100}% - 10px)` }}
          className="absolute w-7 h-5 rounded bg-gradient-to-b from-[#9CA8BA] via-[#5D687A] to-[#343C4A] border border-slate-300/40 shadow-lg flex items-center justify-center pointer-events-none"
        >
          <span className="w-5 h-0.5 bg-white" />
        </div>
      </div>

      <button
        type="button"
        disabled={disabled}
        onClick={() => onStep(-1)}
        aria-label={`Turunkan volume ${label}`}
        title={`Turunkan ${label} (-)`}
        style={{ borderColor: `${color}80` }}
        className="w-full max-w-[44px] h-8 rounded bg-gradient-to-b from-[#2E384D] to-[#171E2B] border hover:brightness-125 text-white text-sm font-mono font-black flex items-center justify-center active:scale-95 disabled:opacity-40 cursor-pointer shadow"
      >
        -
      </button>

      <div className="flex flex-col items-center leading-tight">
        <span className="text-[10px] font-mono font-extrabold text-slate-100">{pctReadout}</span>
        <span className="text-[8px] font-mono text-slate-400">{dbReadout}</span>
      </div>
    </div>
  );
}

function SegmentedLedMeter({
  label,
  value,
  norm,
  amberOnly = false,
  topDown = false,
}: {
  label: string;
  value: string;
  norm: number;
  amberOnly?: boolean;
  topDown?: boolean;
}) {
  const clamped = Math.max(0, Math.min(1, norm));
  const [peak, setPeak] = useState(0);

  useEffect(() => {
    setPeak((p) => (clamped >= p ? clamped : Math.max(clamped, p - 0.03)));
  }, [clamped]);

  const total = 16;
  const lit = Math.round(clamped * total);
  const peakIdx = Math.min(total - 1, Math.floor(peak * (total - 1)));

  return (
    <div className="flex flex-col items-center gap-1 h-full">
      <span className="text-[9px] font-mono font-bold text-slate-400">{label}</span>
      <div className="flex-1 w-3.5 flex flex-col justify-between py-0.5">
        {Array.from({ length: total }).map((_, rowIdx) => {
          const segIdx = topDown ? rowIdx : total - 1 - rowIdx;
          const isLit = segIdx < lit || (!topDown && peak > 0.04 && segIdx === peakIdx);
          const segColor = amberOnly
            ? segIdx >= 12 ? '#EF4444' : '#F59E0B'
            : segIdx >= 13 ? '#EF4444' : segIdx >= 10 ? '#F59E0B' : '#22C55E';
          return (
            <div
              key={rowIdx}
              style={{
                backgroundColor: segColor,
                opacity: isLit ? 1 : 0.14,
              }}
              className="w-full h-1.5 rounded-[1px]"
            />
          );
        })}
      </div>
      <span className="text-[9px] font-mono text-slate-200">{value}</span>
    </div>
  );
}

function SegmentedLufsLedMeter({ shortLufs, integLufs }: { shortLufs: number; integLufs: number }) {
  const norm = Math.max(0, Math.min(1, (shortLufs + 42) / 42));
  const inSweetSpot = shortLufs >= -16.5 && shortLufs <= -11.5;
  const total = 16;
  const lit = Math.round(norm * total);

  return (
    <div className="flex flex-col items-center gap-1 h-full">
      <span className="text-[9px] font-mono font-bold text-cyan-300">LUF</span>
      <div className="flex-1 w-3.5 flex flex-col justify-between py-0.5 relative">
        {Array.from({ length: total }).map((_, rowIdx) => {
          const segIdx = total - 1 - rowIdx;
          const isLit = segIdx < lit;
          const segColor = segIdx >= 13
            ? '#EF4444'
            : segIdx >= 9 && segIdx <= 11
              ? (inSweetSpot ? '#10B981' : '#22D3EE')
              : '#06B6D4';
          return (
            <div
              key={rowIdx}
              style={{ backgroundColor: segColor, opacity: isLit ? 1 : 0.14 }}
              className="w-full h-1.5 rounded-[1px]"
            />
          );
        })}
        <div style={{ bottom: '66.6%' }} className="absolute left-0 right-0 h-0.5 bg-white/90 pointer-events-none" />
      </div>
      <span className="text-[9px] font-mono font-bold text-emerald-400">{integLufs.toFixed(0)}</span>
    </div>
  );
}

function createSynthesizedWavUrl(durationSec: number): string {
  const sampleRate = 48000;
  const frames = sampleRate * Math.max(1, durationSec);
  const dataBytes = frames * 2 * 2;
  const buffer = new ArrayBuffer(44 + dataBytes);
  const view = new DataView(buffer);

  const writeStr = (offset: number, s: string) => {
    for (let i = 0; i < s.length; i++) view.setUint8(offset + i, s.charCodeAt(i));
  };
  writeStr(0, 'RIFF');
  view.setUint32(4, 36 + dataBytes, true);
  writeStr(8, 'WAVE');
  writeStr(12, 'fmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, 2, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * 4, true);
  view.setUint16(32, 4, true);
  view.setUint16(34, 16, true);
  writeStr(36, 'data');
  view.setUint32(40, dataBytes, true);

  let off = 44;
  for (let i = 0; i < frames; i++) {
    const t = i / sampleRate;
    const env = Math.min(1, t * 4) * Math.min(1, (durationSec - t) * 4);
    const tone = (Math.sin(2 * Math.PI * 220 * t) * 0.15 + Math.sin(2 * Math.PI * 330 * t) * 0.1) * env;
    const pcm = Math.max(-32767, Math.min(32767, Math.round(tone * 32767)));
    view.setInt16(off, pcm, true);
    view.setInt16(off + 2, pcm, true);
    off += 4;
  }
  return URL.createObjectURL(new Blob([buffer], { type: 'audio/wav' }));
}

function drawSpectrum(
  canvas: HTMLCanvasElement | null,
  snap: ConsoleTelemetry,
  hasWallpaper = false,
  fxEqEnabled = true
) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  const w = canvas.width;
  const h = canvas.height;
  if (w <= 16 || h <= 16) return;
  ctx.clearRect(0, 0, w, h);

  const minDb = -84;
  const maxDb = 6;
  const dbToY = (db: number) => h * (1 - Math.max(0, Math.min(1, (db - minDb) / (maxDb - minDb))));

  ctx.strokeStyle = hasWallpaper ? 'rgba(59, 78, 110, 0.35)' : '#151E2E';
  ctx.lineWidth = 1;
  [-72, -48, -24, 0].forEach((db) => {
    const y = dbToY(db);
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
    ctx.stroke();
  });

  const n = snap.rawBands.length;
  const stepX = w / Math.max(1, n - 1);

  const barCount = 32;
  const slotW = w / barCount;
  const barW = Math.max(2, slotW * 0.6);
  for (let b = 0; b < barCount; b++) {
    const bandIdx = Math.min(n - 1, Math.floor((b * n) / barCount));
    const db = snap.procBands[bandIdx];
    const norm = Math.max(0.02, Math.min(1, (db - minDb) / (maxDb - minDb)));
    const barH = Math.max(3, h * norm * 0.9);
    const bx = b * slotW + (slotW - barW) * 0.5;
    const by = Math.max(0, h - barH);
    ctx.fillStyle =
      norm > 0.78
        ? `rgba(246, 217, 131, ${hasWallpaper ? 0.38 : 0.24})`
        : b % 3 === 0
          ? `rgba(34, 211, 238, ${hasWallpaper ? 0.38 : 0.24})`
          : `rgba(16, 185, 129, ${hasWallpaper ? 0.34 : 0.2})`;
    ctx.fillRect(bx, by, barW, barH);
  }

  ctx.save();
  ctx.setLineDash([5, 4]);
  ctx.strokeStyle = hasWallpaper ? '#94A3B8' : '#64748B';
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

  const grad = ctx.createLinearGradient(0, 0, 0, h);
  grad.addColorStop(0, 'rgba(34, 211, 238, 0.24)');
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

  const eqZero = h * 0.42;
  ctx.strokeStyle = fxEqEnabled ? '#F59E0B' : 'rgba(148, 163, 184, 0.45)';
  ctx.lineWidth = 2;
  ctx.beginPath();
  for (let i = 0; i < n; i++) {
    const x = i * stepX;
    const val = fxEqEnabled ? snap.eqCurve[i] : 0;
    const y = Math.max(6, Math.min(Math.max(6, h - 6), eqZero - val * (h * 0.016)));
    if (i === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.stroke();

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

function drawOwnerEqualizer(canvas: HTMLCanvasElement | null, snap: ConsoleTelemetry) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  const w = canvas.width;
  const h = canvas.height;
  if (w <= 8 || h <= 8) return;

  ctx.clearRect(0, 0, w, h);
  const cx = w * 0.5;
  const cy = h * 0.5;
  const maxR = Math.min(w, h) * 0.5;
  const innerR = Math.max(8, maxR * 0.66);
  const maxBarLen = Math.max(2, maxR - innerR - 2);
  const levelNorm = Math.max(0, Math.min(1, (snap.outputPeakDbfs + 54) / 54));

  if (levelNorm > 0.04) {
    const halo = ctx.createRadialGradient(cx, cy, innerR * 0.6, cx, cy, maxR);
    halo.addColorStop(0, `rgba(34, 211, 238, ${(0.35 * levelNorm).toFixed(3)})`);
    halo.addColorStop(0.65, `rgba(246, 217, 131, ${(0.18 * levelNorm).toFixed(3)})`);
    halo.addColorStop(1, 'rgba(0, 0, 0, 0)');
    ctx.fillStyle = halo;
    ctx.beginPath();
    ctx.arc(cx, cy, maxR, 0, Math.PI * 2);
    ctx.fill();
  }

  const barCount = 24;
  const bandsSize = snap.procBands.length;
  const colors = ['#22D3EE', '#10B981', '#F6D983'];
  ctx.lineWidth = 3.2;
  ctx.lineCap = 'round';

  for (let i = 0; i < barCount; i++) {
    const bandIdx = bandsSize > 0 ? Math.min(bandsSize - 1, Math.floor((i * bandsSize) / barCount)) : 0;
    const db = bandsSize > 0 ? snap.procBands[bandIdx] : -84;
    const bandEnergy = Math.max(0.08, Math.min(1, (db + 74) / 68));
    const barLen = Math.max(1.5, Math.min(maxBarLen, maxBarLen * (0.18 + 0.82 * bandEnergy)));
    const angle = (i / barCount) * Math.PI * 2 - Math.PI / 2;

    const x1 = cx + innerR * Math.cos(angle);
    const y1 = cy + innerR * Math.sin(angle);
    const x2 = cx + (innerR + barLen) * Math.cos(angle);
    const y2 = cy + (innerR + barLen) * Math.sin(angle);

    ctx.strokeStyle = colors[i % 3];
    ctx.globalAlpha = Math.max(0.35, Math.min(1, 0.45 + 0.55 * bandEnergy));
    ctx.beginPath();
    ctx.moveTo(x1, y1);
    ctx.lineTo(x2, y2);
    ctx.stroke();
  }
  ctx.globalAlpha = 1;
}
