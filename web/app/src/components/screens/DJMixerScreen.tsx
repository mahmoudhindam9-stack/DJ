import React, { useState, useEffect, useRef } from 'react';
import { AudioItem, SamplePad, ThemeColors } from '../../types';
import { deckAEngine, deckBEngine, DJEffectType } from '../../audio/DJDeckEngine';
import { samplerEngine } from '../../audio/SamplerEngine';
import { micEngine } from '../../audio/MicEngine';
import { mainAudioEngine } from '../../audio/AudioEngine';
import {
  Play,
  Pause,
  RotateCcw,
  Disc,
  Sliders,
  Zap,
  Sparkles,
  Mic,
  MicOff,
  CircleDot,
  Square,
  FolderOpen
} from 'lucide-react';
import { cloudSyncService } from '../../services/CloudSyncService';
import { THEMES } from '../../utils/theme';
import './DJMixerScreen.css';

interface Props {
  library?: AudioItem[];
  audioLibrary?: AudioItem[];
  themeColors?: ThemeColors;
  isArabic?: boolean;
  isAr?: boolean;
  onPauseMainPlayer: () => void;
  onImportFiles?: (files: FileList | File[]) => Promise<number>;
  externalLoadRequest?: { song: AudioItem; deck: 'A' | 'B'; id: string } | null;
  onClearExternalLoad?: () => void;
}

const toArabicDigits = (value: number | string): string =>
  String(value).replace(/\d/g, (d) => '٠١٢٣٤٥٦٧٨٩'[Number(d)]);


interface DailyDJScheduleBlock {
  id: string;
  startTime: string;
  endTime: string;
  description: string;
}

const DAILY_DJ_SCHEDULE_STORAGE_KEY = 'dj.daily-schedule.v1';
const DEFAULT_DAILY_DJ_SCHEDULE: DailyDJScheduleBlock[] = [
  { id: 'morning', startTime: '10:00', endTime: '12:00', description: 'موسيقى هادئة للصباح' },
  { id: 'birthday', startTime: '12:00', endTime: '14:00', description: 'عيد ميلاد و Birthday Party' },
  { id: 'afternoon', startTime: '14:00', endTime: '16:00', description: 'موسيقى هادئة بعد الظهر' },
  { id: 'afro-evening', startTime: '16:00', endTime: '18:00', description: 'Afrobeats وأغاني جنوب سودانية وأفريقية' }
];

function readDailyDJSchedule(): DailyDJScheduleBlock[] {
  if (typeof window === 'undefined') return DEFAULT_DAILY_DJ_SCHEDULE;
  try {
    const saved = window.localStorage.getItem(DAILY_DJ_SCHEDULE_STORAGE_KEY);
    if (!saved) return DEFAULT_DAILY_DJ_SCHEDULE;
    const parsed = JSON.parse(saved);
    if (!Array.isArray(parsed)) return DEFAULT_DAILY_DJ_SCHEDULE;
    return parsed
      .filter((item): item is DailyDJScheduleBlock =>
        item && typeof item.id === 'string' &&
        typeof item.startTime === 'string' &&
        typeof item.endTime === 'string' &&
        typeof item.description === 'string'
      )
      .slice(0, 24);
  } catch {
    return DEFAULT_DAILY_DJ_SCHEDULE;
  }
}

function scheduleTimeToMinutes(value: string): number {
  const match = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(value);
  return match ? Number(match[1]) * 60 + Number(match[2]) : -1;
}

function getCurrentDailyDJBlock(
  blocks: DailyDJScheduleBlock[],
  now: Date
): DailyDJScheduleBlock | null {
  const currentMinutes = now.getHours() * 60 + now.getMinutes();
  return blocks.find((block) => {
    const start = scheduleTimeToMinutes(block.startTime);
    const end = scheduleTimeToMinutes(block.endTime);
    return start >= 0 && end > start && currentMinutes >= start && currentMinutes < end;
  }) || null;
}

function validateDailyDJSchedule(blocks: DailyDJScheduleBlock[]): string {
  if (blocks.length === 0) return 'Add at least one time block.';
  const sorted = [...blocks].sort((a, b) => scheduleTimeToMinutes(a.startTime) - scheduleTimeToMinutes(b.startTime));
  for (let index = 0; index < sorted.length; index += 1) {
    const block = sorted[index];
    const start = scheduleTimeToMinutes(block.startTime);
    const end = scheduleTimeToMinutes(block.endTime);
    if (!block.description.trim()) return 'Every time block needs a situation or music description.';
    if (start < 0 || end < 0 || end <= start) return 'Each block must have a valid end time after its start time.';
    if (index > 0 && start < scheduleTimeToMinutes(sorted[index - 1].endTime)) {
      return 'Time blocks cannot overlap. Adjust the start or end time.';
    }
  }
  return '';
}

function buildDailyDJSearchQuery(description: string): string {
  const normalized = description.trim();
  const isArabicMusic = /(?:\barabic\b|عربي(?:ة)?|أغاني?\s*عربي|موسيقى\s*عربي)/i.test(normalized);
  const mood = /عيد\s*ميلاد|birthday|party|بارتي|حفلة/i.test(normalized)
    ? 'birthday party upbeat dance'
    : /هادئ|هدوء|chill|soft|relax|lounge/i.test(normalized)
      ? 'chill lounge soft R&B Afro soul'
      : /صباح|morning/i.test(normalized)
        ? 'morning feel good'
        : /بعد\s*الظهر|afternoon/i.test(normalized)
          ? 'afternoon mellow feel good'
          : /زفاف|عرس|wedding/i.test(normalized)
            ? 'wedding celebration dance'
            : /رياضة|تمرين|workout|gym/i.test(normalized)
              ? 'high energy dance'
              : /رومانسي|romantic|dinner/i.test(normalized)
                ? 'romantic soul R&B'
                : 'popular feel good hits';
  const languageAndRegion = isArabicMusic
    ? 'Arabic songs Sudanese Arabic'
    : 'English Afrobeats Afropop South Sudanese East African';
  return `${normalized.slice(0, 34)} ${mood} ${languageAndRegion}`.replace(/\s+/g, ' ').trim().slice(0, 120);
}

interface YouTubeMetadata {
  videoId: string;
  url: string;
  title: string;
  authorName: string;
  thumbnailUrl: string;
  provider: string;
}


interface YouTubeSearchItem {
  id: string;
  title: string;
  channel: string;
  thumbnail: string;
  publishedAt?: string;
  duration?: string;
}

interface YouTubePlayerApi {
  playVideo: () => void;
  pauseVideo: () => void;
  stopVideo: () => void;
  loadVideoById: (videoId: string) => void;
  cueVideoById: (videoId: string) => void;
  setVolume: (volume: number) => void;
  getCurrentTime: () => number;
  getDuration: () => number;
  getPlayerState: () => number;
  destroy: () => void;
}

declare global {
  interface Window {
    YT?: any;
    onYouTubeIframeAPIReady?: () => void;
  }
}

let youtubeIframeApiPromise: Promise<void> | null = null;

function ensureYouTubeIframeApi(): Promise<void> {
  if (typeof window === 'undefined') return Promise.reject(new Error('YouTube player requires a browser.'));
  if (window.YT?.Player) return Promise.resolve();
  if (youtubeIframeApiPromise) return youtubeIframeApiPromise;

  const pending = new Promise<void>((resolve, reject) => {
    let settled = false;
    let pollTimer: number | null = null;
    let timeoutTimer: number | null = null;

    const cleanup = () => {
      if (pollTimer !== null) window.clearInterval(pollTimer);
      if (timeoutTimer !== null) window.clearTimeout(timeoutTimer);
    };
    const fail = (error: Error) => {
      if (settled) return;
      settled = true;
      cleanup();
      reject(error);
    };
    const ready = () => {
      if (settled || !window.YT?.Player) return;
      settled = true;
      cleanup();
      resolve();
    };

    timeoutTimer = window.setTimeout(
      () => fail(new Error('YouTube player API did not become ready within 20 seconds. Check that youtube.com scripts are allowed by the browser or network.')),
      20000
    );

    const previousCallback = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      try {
        previousCallback?.();
      } catch (error) {
        console.warn('Previous YouTube IFrame API callback failed:', error);
      }
      ready();
    };

    // The API can finish before the DJ screen mounts. Polling also protects
    // against another script replacing the single global ready callback.
    pollTimer = window.setInterval(ready, 100);

    let script = document.querySelector<HTMLScriptElement>(
      'script[data-dj-youtube-iframe-api="true"], script[src*="youtube.com/iframe_api"]'
    );
    if (!script) {
      script = document.createElement('script');
      script.src = 'https://www.youtube.com/iframe_api';
      script.async = true;
      script.dataset.djYoutubeIframeApi = 'true';
    }
    script.addEventListener('error', () => {
      fail(new Error('The browser could not download https://www.youtube.com/iframe_api.'));
    }, { once: true });
    if (!document.head.contains(script)) document.head.appendChild(script);
    ready();
  });

  youtubeIframeApiPromise = pending.catch((error: unknown) => {
    // Allow a later screen mount to make a clean retry after a transient failure.
    youtubeIframeApiPromise = null;
    throw error;
  });
  return youtubeIframeApiPromise;
}

interface YouTubeDeckEmbedProps {
  deck: 'A' | 'B';
  videoId: string | null;
  playRequest: number;
  onReady: (player: YouTubePlayerApi) => void;
  onStateChange: (state: number) => void;
  onError: (code: number, message?: string) => void;
}

const YouTubeDeckEmbed: React.FC<YouTubeDeckEmbedProps> = ({
  deck, videoId, playRequest, onReady, onStateChange, onError
}) => {
  const hostRef = useRef<HTMLDivElement | null>(null);
  const playerRef = useRef<YouTubePlayerApi | null>(null);
  const lastPlayRequestRef = useRef(playRequest);
  const latestVideoIdRef = useRef(videoId);
  const latestPlayRequestRef = useRef(playRequest);
  latestVideoIdRef.current = videoId;
  latestPlayRequestRef.current = playRequest;
  const onReadyRef = useRef(onReady);
  const onStateRef = useRef(onStateChange);
  const onErrorRef = useRef(onError);
  onReadyRef.current = onReady;
  onStateRef.current = onStateChange;
  onErrorRef.current = onError;

  useEffect(() => {
    let disposed = false;

    const initializePlayer = async () => {
      await ensureYouTubeIframeApi();

      // React commits the host div before effects, but waiting one animation
      // frame guarantees YouTube receives the live, unique element for this deck.
      await new Promise<void>((resolve) => window.requestAnimationFrame(() => resolve()));
      const host = hostRef.current;
      if (disposed) return;
      if (!host || !host.isConnected || !host.id || document.getElementById(host.id) !== host) {
        throw new Error(`Deck ${deck} YouTube player container is not mounted in the page.`);
      }
      if (!window.YT?.Player) {
        throw new Error('The YouTube IFrame API loaded without exposing YT.Player.');
      }

      const player = new window.YT.Player(host.id, {
        width: '100%',
        height: '210',
        ...(latestVideoIdRef.current ? { videoId: latestVideoIdRef.current } : {}),
        playerVars: {
          autoplay: 0,
          controls: 1,
          rel: 0,
          playsinline: 1,
          enablejsapi: 1,
          origin: window.location.origin
        },
        events: {
          onReady: (event: any) => {
            if (disposed) {
              try { event.target?.destroy?.(); } catch { /* ignore late ready after unmount */ }
              return;
            }
            playerRef.current = event.target as YouTubePlayerApi;
            onReadyRef.current(playerRef.current);
            const latestVideoId = latestVideoIdRef.current;
            const latestPlayRequest = latestPlayRequestRef.current;
            if (latestVideoId && latestPlayRequest > lastPlayRequestRef.current) {
              lastPlayRequestRef.current = latestPlayRequest;
              playerRef.current.loadVideoById(latestVideoId);
            } else if (latestVideoId) {
              playerRef.current.cueVideoById(latestVideoId);
            }
          },
          onStateChange: (event: any) => onStateRef.current(Number(event.data)),
          onError: (event: any) => onErrorRef.current(Number(event.data))
        }
      });
      playerRef.current = player as YouTubePlayerApi;
    };

    void initializePlayer().catch((error: unknown) => {
      if (disposed) return;
      const message = error instanceof Error ? error.message : String(error);
      onErrorRef.current(-1, message);
      console.error(`Deck ${deck} YouTube IFrame API initialization failed:`, error);
    });

    return () => {
      disposed = true;
      try { playerRef.current?.destroy(); } catch { /* ignore teardown errors */ }
      playerRef.current = null;
    };
  }, [deck]);

  useEffect(() => {
    const player = playerRef.current;
    if (!player || !videoId) return;
    if (playRequest !== lastPlayRequestRef.current) {
      lastPlayRequestRef.current = playRequest;
      player.loadVideoById(videoId);
    } else {
      player.cueVideoById(videoId);
    }
  }, [videoId, playRequest]);

  return (
    <div className="w-full overflow-hidden rounded-lg bg-black" style={{ minHeight: 210 }}>
      <div ref={hostRef} id={`dj-youtube-player-${deck.toLowerCase()}`} className="w-full min-h-[210px]" />
    </div>
  );
};

function extractYouTubeVideoId(value: string): string | null {
  try {
    const parsed = new URL(value.trim());
    const host = parsed.hostname.toLowerCase().replace(/^www\./, '');
    if (!['youtube.com', 'm.youtube.com', 'music.youtube.com', 'youtu.be'].includes(host)) return null;
    const pathParts = parsed.pathname.split('/').filter(Boolean);
    let videoId = parsed.searchParams.get('v') || '';
    if (host === 'youtu.be') videoId = pathParts[0] || '';
    if (!videoId && ['shorts', 'embed', 'live'].includes(pathParts[0])) videoId = pathParts[1] || '';
    return /^[A-Za-z0-9_-]{11}$/.test(videoId) ? videoId : null;
  } catch {
    return null;
  }
}

export const DJMixerScreen: React.FC<Props> = ({
  library,
  audioLibrary,
  isArabic,
  isAr,
  themeColors,
  onPauseMainPlayer,
  onImportFiles,
  externalLoadRequest,
  onClearExternalLoad
}) => {
  const tracks = library || audioLibrary || [];
  const isRtlAr = Boolean(isArabic ?? isAr);
  const mixerTheme = themeColors ?? THEMES.DJ_BLUE;
  const mixerThemeStyle = {
    '--dj-mixer-background': mixerTheme.background,
    '--dj-mixer-surface': mixerTheme.surface,
    '--dj-mixer-surface-variant': mixerTheme.surfaceVariant,
    '--dj-mixer-surface-hover': mixerTheme.surfaceHover,
    '--dj-mixer-border': mixerTheme.border,
    '--dj-mixer-text': mixerTheme.textPrimary,
    '--dj-mixer-text-secondary': mixerTheme.textSecondary,
    '--dj-mixer-text-muted': mixerTheme.textMuted,
    '--dj-mixer-primary': mixerTheme.primary,
    '--dj-mixer-primary-hover': mixerTheme.primaryHover,
    '--dj-mixer-secondary': mixerTheme.secondary,
    '--dj-mixer-accent-a': mixerTheme.accentA,
    '--dj-mixer-accent-b': mixerTheme.accentB,
  } as React.CSSProperties;

  // Deck A State
  const [songA, setSongA] = useState<AudioItem | null>(deckAEngine.currentTrack);
  const [playingA, setPlayingA] = useState(deckAEngine.isPlaying);
  const [posAMs, setPosAMs] = useState(deckAEngine.currentTimeMs);
  const [durAMs, setDurAMs] = useState(deckAEngine.durationMs);
  const [volA, setVolA] = useState(deckAEngine.volume);
  const [speedA, setSpeedA] = useState(deckAEngine.pitch);
  const [bassA, setBassA] = useState(0);
  const [midA, setMidA] = useState(0);
  const [highA, setHighA] = useState(0);
  const [loopA, setLoopA] = useState(deckAEngine.loopBeats > 0);

  // Deck B State
  const [songB, setSongB] = useState<AudioItem | null>(deckBEngine.currentTrack);
  const [playingB, setPlayingB] = useState(deckBEngine.isPlaying);
  const [posBMs, setPosBMs] = useState(deckBEngine.currentTimeMs);
  const [durBMs, setDurBMs] = useState(deckBEngine.durationMs);
  const [volB, setVolB] = useState(deckBEngine.volume);
  const [speedB, setSpeedB] = useState(deckBEngine.pitch);
  const [bassB, setBassB] = useState(0);
  const [midB, setMidB] = useState(0);
  const [highB, setHighB] = useState(0);
  const [loopB, setLoopB] = useState(deckBEngine.loopBeats > 0);

  // Crossfader (-1 = Full A, 0 = Center, 1 = Full B)
  const [crossfader, setCrossfader] = useState(0);

  // Center FX & 10-band EQ & Sampler Bank
  const [activePadBank, setActivePadBank] = useState<'A' | 'B' | 'C' | 'D'>('A');
  const [activeFx, setActiveFx] = useState<DJEffectType>('fx_delay');
  const [fxWet, setFxWet] = useState<number>(0.35);
  const [masterEqBands, setMasterEqBands] = useState<number[]>([2, 1, 0, 0, 1, 1, 0, 1, 2, 2]);
  const [activePadId, setActivePadId] = useState<string | null>(null);

  // Mic & Recording
  const [micActive, setMicActive] = useState(micEngine.isMicEnabled);
  const [isRecording, setIsRecording] = useState(micEngine.isRecording);
  const [pickerDeck, setPickerDeck] = useState<'A' | 'B' | null>(null);

  // Official YouTube search and visible independent players for Deck A and Deck B.
  const [ytQuery, setYtQuery] = useState('');
  const [ytResults, setYtResults] = useState<YouTubeSearchItem[]>([]);
  const [ytSearchLoading, setYtSearchLoading] = useState(false);
  const [ytSearchError, setYtSearchError] = useState('');
  const [ytSearchFallbackUrl, setYtSearchFallbackUrl] = useState('');
  const [ytAutomationMode, setYtAutomationMode] = useState<'manual' | 'auto-a' | 'auto-b' | 'fill-both' | 'auto-dj' | 'mix-both'>('manual');
  const [ytTargetDeck, setYtTargetDeck] = useState<'A' | 'B'>('A');
  const [ytFillNextDeck, setYtFillNextDeck] = useState<'A' | 'B'>('A');
  const [ytQueue, setYtQueue] = useState<YouTubeSearchItem[]>([]);

  const [dailyDJSchedule, setDailyDJSchedule] = useState<DailyDJScheduleBlock[]>(readDailyDJSchedule);
  const [dailyDJEnabled, setDailyDJEnabled] = useState(false);
  const [dailyDJStatus, setDailyDJStatus] = useState('');
  const [dailyDJActiveBlockId, setDailyDJActiveBlockId] = useState<string | null>(null);
  const dailyDJEnabledRef = useRef(false);
  const dailyDJBusyRef = useRef(false);
  const dailyDJAttemptedKeyRef = useRef<string | null>(null);
  const dailyDJCurrentKeyRef = useRef<string | null>(null);

  const [ytAutoDjActive, setYtAutoDjActive] = useState(false);
  const [ytMetaA, setYtMetaA] = useState<YouTubeMetadata | null>(null);
  const [ytMetaB, setYtMetaB] = useState<YouTubeMetadata | null>(null);
  const [ytVideoIdA, setYtVideoIdA] = useState<string | null>(null);
  const [ytVideoIdB, setYtVideoIdB] = useState<string | null>(null);
  const [ytPlayingA, setYtPlayingA] = useState(false);
  const [ytPlayingB, setYtPlayingB] = useState(false);
  const [ytPlayRequestA, setYtPlayRequestA] = useState(0);
  const [ytPlayerReadyA, setYtPlayerReadyA] = useState(false);
  const [ytPlayerReadyB, setYtPlayerReadyB] = useState(false);

  const ytPlayerARef = useRef<YouTubePlayerApi | null>(null);
  const ytPlayerBRef = useRef<YouTubePlayerApi | null>(null);
  const ytVideoIdARef = useRef<string | null>(null);
  const ytVideoIdBRef = useRef<string | null>(null);
  const ytQueueRef = useRef<YouTubeSearchItem[]>([]);
  const ytAutoDjActiveRef = useRef(false);
  const ytAutoIndexRef = useRef(0);
  const ytReadyARef = useRef(false);
  const ytReadyBRef = useRef(false);
  const ytPendingHandoffDeckRef = useRef<'A' | 'B' | null>(null);
  const ytQueuedDecksRef = useRef({ A: false, B: false });
  const ytCurrentAutoDeckRef = useRef<'A' | 'B'>('A');
  const ytTransitioningFromRef = useRef<'A' | 'B' | null>(null);
  const ytCrossfadeTimerRef = useRef<number | null>(null);
  const ytTransitionGuardTimerRef = useRef<number | null>(null);
  ytVideoIdARef.current = ytVideoIdA;
  ytVideoIdBRef.current = ytVideoIdB;
  ytQueueRef.current = ytQueue;

  dailyDJEnabledRef.current = dailyDJEnabled;

  useEffect(() => {
    try {
      window.localStorage.setItem(DAILY_DJ_SCHEDULE_STORAGE_KEY, JSON.stringify(dailyDJSchedule));
    } catch (error) {
      console.warn('Could not save the DJ daily schedule on this device:', error);
    }
  }, [dailyDJSchedule]);


  const assignYouTubeToDeck = (deck: 'A' | 'B', item: YouTubeSearchItem) => {
    onPauseMainPlayer();
    const metadata: YouTubeMetadata = {
      videoId: item.id,
      url: 'https://www.youtube.com/watch?v=' + item.id,
      title: item.title,
      authorName: item.channel,
      thumbnailUrl: item.thumbnail,
      provider: 'YouTube'
    };
    if (deck === 'A') {
      ytReadyARef.current = false;
      deckAEngine.pause();
      setSongA(null);
      setPlayingA(false);
      setYtPlayingA(false);
      setYtMetaA(metadata);
      setYtVideoIdA(item.id);
    } else {
      ytReadyBRef.current = false;
      deckBEngine.pause();
      setSongB(null);
      setPlayingB(false);
      setYtPlayingB(false);
      setYtMetaB(metadata);
      setYtVideoIdB(item.id);
    }
  };

  const addYouTubeQueueItem = (item: YouTubeSearchItem) => {
    if (ytQueueRef.current.some((queued) => queued.id === item.id)) {
      setYtSearchError(isRtlAr ? 'هذا الفيديو موجود بالفعل في قائمة Auto DJ.' : 'This video is already in the Auto DJ queue.');
      return;
    }
    const nextQueue = [...ytQueueRef.current, item];
    ytQueueRef.current = nextQueue;
    setYtQueue(nextQueue);
    setYtSearchError('');
  };

  const selectYouTubeResult = (item: YouTubeSearchItem) => {
    if (ytAutomationMode === 'auto-a') {
      assignYouTubeToDeck('A', item);
    } else if (ytAutomationMode === 'auto-b') {
      assignYouTubeToDeck('B', item);
    } else if (ytAutomationMode === 'fill-both') {
      const target = ytFillNextDeck;
      assignYouTubeToDeck(target, item);
      setYtFillNextDeck(target === 'A' ? 'B' : 'A');
    } else if (ytAutomationMode === 'auto-dj') {
      addYouTubeQueueItem(item);
    } else {
      assignYouTubeToDeck(ytTargetDeck, item);
    }
  };

  const searchYouTube = async () => {
    const query = ytQuery.trim();
    if (!query) return;
    setYtSearchLoading(true);
    setYtSearchError('');
    setYtSearchFallbackUrl('');
    setYtResults([]);
    const directVideoId = extractYouTubeVideoId(query);
    try {
      let items: YouTubeSearchItem[] = [];
      if (directVideoId) {
        const response = await fetch('/api/youtube/resolve?id=' + encodeURIComponent(directVideoId), { headers: { Accept: 'application/json' } });
        const payload = await response.json().catch(() => null) as {
          ok?: boolean; error?: string; item?: YouTubeSearchItem;
        } | null;
        if (!response.ok || !payload?.ok || !payload.item) {
          throw new Error(payload?.error || ('YouTube link lookup failed (HTTP ' + response.status + ').'));
        }
        items = [payload.item];
      } else {
        const response = await fetch('/api/youtube/search?q=' + encodeURIComponent(query.slice(0, 120)), { headers: { Accept: 'application/json' } });
        const payload = await response.json().catch(() => null) as {
          ok?: boolean; error?: string; items?: YouTubeSearchItem[];
        } | null;
        if (!response.ok || !payload?.ok) {
          throw new Error(payload?.error || ('YouTube search failed (HTTP ' + response.status + ').'));
        }
        items = payload.items || [];
      }
      setYtResults(items);
      if (items.length === 0) {
        setYtSearchError(isRtlAr ? 'لم يتم العثور على فيديوهات قابلة للتشغيل.' : 'No embeddable YouTube videos were found.');
      }
    } catch (error) {
      const rawMessage = error instanceof Error ? error.message : 'YouTube search failed.';
      const missingApiKey = !directVideoId && /YOUTUBE_API_KEY|not configured/i.test(rawMessage);
      setYtSearchError(missingApiKey
        ? (isRtlAr
          ? 'البحث باسم الأغنية يحتاج تفعيل مفتاح YouTube في Vercel. يمكنك فتح نتائج YouTube ولصق رابط الفيديو هنا مؤقتًا.'
          : 'Song-name search needs the YouTube API key in Vercel. Open YouTube results and paste a video link here for now.')
        : rawMessage);
      if (missingApiKey) {
        setYtSearchFallbackUrl('https://www.youtube.com/results?search_query=' + encodeURIComponent(query));
      }
    } finally {
      setYtSearchLoading(false);
    }
  };

  const startAutoDJ = () => {
    const queue = ytQueueRef.current;
    if (queue.length === 0) {
      setYtSearchError(isRtlAr ? 'أضف أغنية واحدة على الأقل إلى قائمة Auto DJ.' : 'Add at least one video to the Auto DJ queue.');
      return;
    }
    if (!ytPlayerReadyA || !ytPlayerARef.current || (queue.length > 1 && (!ytPlayerReadyB || !ytPlayerBRef.current))) {
      setYtSearchError(isRtlAr ? 'انتظر حتى يجهز مشغلا الديكين.' : 'Wait until the deck players are ready.');
      return;
    }
    if (ytCrossfadeTimerRef.current !== null) window.clearInterval(ytCrossfadeTimerRef.current);
    if (ytTransitionGuardTimerRef.current !== null) window.clearTimeout(ytTransitionGuardTimerRef.current);
    ytCrossfadeTimerRef.current = null;
    ytTransitionGuardTimerRef.current = null;
    ytCurrentAutoDeckRef.current = 'A';
    ytTransitioningFromRef.current = null;
    ytAutoDjActiveRef.current = true;
    setYtAutoDjActive(true);
    ytAutoIndexRef.current = Math.min(2, queue.length);
    ytPendingHandoffDeckRef.current = null;
    ytQueuedDecksRef.current = { A: false, B: Boolean(queue[1]) };
    // Deck A starts after the explicit Start action; Deck B must report CUED before handoff.
    ytReadyARef.current = false;
    ytReadyBRef.current = false;
    assignYouTubeToDeck('A', queue[0]);
    if (queue[1]) {
      assignYouTubeToDeck('B', queue[1]);
    } else {
      ytQueuedDecksRef.current.B = false;
      ytPlayerBRef.current?.stopVideo();
      setYtPlayingB(false);
      setPlayingB(false);
      setYtVideoIdB(null);
      setYtMetaB(null);
      ytReadyBRef.current = false;
    }
    setYtPlayRequestA((request) => request + 1);
  };

  const stopAutoDJ = () => {
    ytAutoDjActiveRef.current = false;
    setYtAutoDjActive(false);
    if (ytCrossfadeTimerRef.current !== null) window.clearInterval(ytCrossfadeTimerRef.current);
    if (ytTransitionGuardTimerRef.current !== null) window.clearTimeout(ytTransitionGuardTimerRef.current);
    ytCrossfadeTimerRef.current = null;
    ytTransitionGuardTimerRef.current = null;
    ytCurrentAutoDeckRef.current = 'A';
    ytTransitioningFromRef.current = null;
    ytReadyARef.current = false;
    ytReadyBRef.current = false;
    ytPendingHandoffDeckRef.current = null;
    ytQueuedDecksRef.current = { A: false, B: false };
    ytPlayerARef.current?.pauseVideo();
    ytPlayerBRef.current?.pauseVideo();
    setYtPlayingA(false);
    setYtPlayingB(false);
    setPlayingA(false);
    setPlayingB(false);
  };


  const updateDailyDJBlock = (id: string, patch: Partial<DailyDJScheduleBlock>) => {
    setDailyDJSchedule((current) => current.map((block) => block.id === id ? { ...block, ...patch } : block));
  };

  const addDailyDJBlock = () => {
    if (dailyDJSchedule.length >= 24) return;
    const id = typeof crypto !== 'undefined' && 'randomUUID' in crypto
      ? crypto.randomUUID()
      : `block-${Date.now()}-${dailyDJSchedule.length}`;
    setDailyDJSchedule((current) => [
      ...current,
      { id, startTime: '18:00', endTime: '20:00', description: '' }
    ]);
  };

  const startScheduledDJBlock = async (block: DailyDJScheduleBlock, scheduleKey: string) => {
    if (dailyDJBusyRef.current || dailyDJAttemptedKeyRef.current === scheduleKey) return;
    if (!ytPlayerReadyA || !ytPlayerReadyB || !ytPlayerARef.current || !ytPlayerBRef.current) {
      setDailyDJStatus(isRtlAr ? 'في انتظار جاهزية مشغلي YouTube للديكين...' : 'Waiting for both YouTube deck players to become ready...');
      return;
    }

    dailyDJBusyRef.current = true;
    dailyDJAttemptedKeyRef.current = scheduleKey;
    const query = buildDailyDJSearchQuery(block.description);
    setDailyDJStatus(isRtlAr ? `جارٍ تجهيز الموسيقى: ${block.description}` : `Preparing music for: ${block.description}`);

    try {
      const response = await fetch('/api/youtube/search?q=' + encodeURIComponent(query) + '&limit=50', {
        headers: { Accept: 'application/json' }
      });
      const payload = await response.json().catch(() => null) as {
        ok?: boolean;
        error?: string;
        items?: YouTubeSearchItem[];
      } | null;
      if (!response.ok || !payload?.ok) {
        throw new Error(payload?.error || ('Scheduled YouTube search failed (HTTP ' + response.status + ').'));
      }

      const items = (payload.items || []).filter((item, index, all) =>
        item.id && all.findIndex((candidate) => candidate.id === item.id) === index
      );
      if (items.length === 0) throw new Error(isRtlAr ? 'لم يعثر YouTube على أغنيات لهذه الفترة.' : 'YouTube did not return tracks for this time block.');

      const currentBlock = getCurrentDailyDJBlock(dailyDJSchedule, new Date());
      if (!dailyDJEnabledRef.current || currentBlock?.id !== block.id) return;

      stopAutoDJ();
      ytQueueRef.current = items;
      setYtQueue(items);
      setYtQuery(query);
      setYtSearchError('');
      setYtAutomationMode('auto-dj');
      dailyDJCurrentKeyRef.current = scheduleKey;
      setDailyDJActiveBlockId(block.id);
      setDailyDJStatus(isRtlAr
        ? `يعمل الآن: ${block.description} — تم تجهيز ${items.length} مقطعًا`
        : `Now playing: ${block.description} — ${items.length} tracks prepared`);
      startAutoDJ();
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Could not prepare the scheduled music.';
      setDailyDJStatus(message);
      setYtSearchError(message);
    } finally {
      dailyDJBusyRef.current = false;
    }
  };

  const startDailyDJSchedule = () => {
    const validationError = validateDailyDJSchedule(dailyDJSchedule);
    if (validationError) {
      setDailyDJStatus(isRtlAr ? 'راجع الأوقات والأوصاف؛ توجد فترة غير صحيحة أو متداخلة.' : validationError);
      return;
    }
    if (!ytPlayerReadyA || !ytPlayerReadyB || !ytPlayerARef.current || !ytPlayerBRef.current) {
      setDailyDJStatus(isRtlAr ? 'انتظر حتى يجهز مشغلا YouTube في الديكين.' : 'Wait until both YouTube deck players are ready, then start the schedule.');
      return;
    }
    stopAutoDJ();
    dailyDJAttemptedKeyRef.current = null;
    dailyDJCurrentKeyRef.current = null;
    dailyDJEnabledRef.current = true;
    setDailyDJEnabled(true);
    setDailyDJActiveBlockId(null);
    setDailyDJStatus(isRtlAr ? 'تم تفعيل الجدول. سيبدأ عند دخول الفترة المحددة.' : 'Daily schedule is armed. Music will start when the next time block begins.');
  };

  const stopDailyDJSchedule = () => {
    dailyDJEnabledRef.current = false;
    setDailyDJEnabled(false);
    dailyDJBusyRef.current = false;
    dailyDJAttemptedKeyRef.current = null;
    dailyDJCurrentKeyRef.current = null;
    setDailyDJActiveBlockId(null);
    stopAutoDJ();
    setDailyDJStatus(isRtlAr ? 'تم إيقاف الجدول اليومي.' : 'Daily schedule stopped.');
  };

  useEffect(() => {
    if (!dailyDJEnabled) return;

    const checkSchedule = () => {
      if (!dailyDJEnabledRef.current) return;
      const now = new Date();
      const block = getCurrentDailyDJBlock(dailyDJSchedule, now);

      if (!block) {
        if (dailyDJCurrentKeyRef.current) {
          stopAutoDJ();
          dailyDJCurrentKeyRef.current = null;
          dailyDJAttemptedKeyRef.current = null;
          setDailyDJActiveBlockId(null);
          setDailyDJStatus(isRtlAr ? 'لا توجد فترة مجدولة الآن. سيبدأ تلقائيًا عند الفترة التالية.' : 'No scheduled block is active. The next block will start automatically.');
        }
        return;
      }

      const dateKey = `${now.getFullYear()}-${now.getMonth() + 1}-${now.getDate()}`;
      const scheduleKey = `${dateKey}:${block.id}`;
      if (dailyDJCurrentKeyRef.current === scheduleKey || dailyDJAttemptedKeyRef.current === scheduleKey) return;
      void startScheduledDJBlock(block, scheduleKey);
    };

    checkSchedule();
    const timer = window.setInterval(checkSchedule, 10000);
    return () => window.clearInterval(timer);
  }, [dailyDJEnabled, dailyDJSchedule, ytPlayerReadyA, ytPlayerReadyB]);

  const playBothYouTubeDecks = () => {
    if (!ytVideoIdA || !ytVideoIdB || !ytPlayerARef.current || !ytPlayerBRef.current) {
      setYtSearchError(isRtlAr ? 'حمّل فيديو في كل ديك أولاً.' : 'Load a video into both decks first.');
      return;
    }
    onPauseMainPlayer();
    ytPlayerARef.current.playVideo();
    ytPlayerBRef.current.playVideo();
  };

  const getYouTubeDeckTargetVolume = (deck: 'A' | 'B') => {
    const gainA = crossfader <= 0 ? 1 : Math.max(0, 1 - crossfader);
    const gainB = crossfader >= 0 ? 1 : Math.max(0, 1 + crossfader);
    return Math.max(0, Math.min(100, Math.round((deck === 'A' ? volA * gainA : volB * gainB) * 100)));
  };

  const startAutoDJHandoff = (nextDeck: 'A' | 'B') => {
    if (ytTransitioningFromRef.current) return;
    const nextReady = nextDeck === 'A' ? ytReadyARef.current : ytReadyBRef.current;
    const nextPlayer = nextDeck === 'A' ? ytPlayerARef.current : ytPlayerBRef.current;
    if (!nextReady || !nextPlayer) {
      ytPendingHandoffDeckRef.current = nextDeck;
      return;
    }

    const endedDeck: 'A' | 'B' = nextDeck === 'A' ? 'B' : 'A';
    const oldPlayer = endedDeck === 'A' ? ytPlayerARef.current : ytPlayerBRef.current;
    const oldIsPlaying = oldPlayer?.getPlayerState?.() === 1;
    const oldDuration = oldIsPlaying ? (oldPlayer?.getDuration?.() || 0) : 0;
    const oldTime = oldIsPlaying ? (oldPlayer?.getCurrentTime?.() || 0) : 0;
    const secondsRemaining = Math.max(0, oldDuration - oldTime);
    const fadeDurationMs = Math.min(8000, Math.round(secondsRemaining * 1000));

    ytPendingHandoffDeckRef.current = null;
    ytQueuedDecksRef.current[nextDeck] = false;
    ytCurrentAutoDeckRef.current = nextDeck;
    ytTransitioningFromRef.current = endedDeck;

    if (nextDeck === 'A') {
      ytReadyARef.current = false;
      setYtPlayingA(true);
      setPlayingA(true);
    } else {
      ytReadyBRef.current = false;
      setYtPlayingB(true);
      setPlayingB(true);
    }

    const oldTargetVolume = getYouTubeDeckTargetVolume(endedDeck);
    const nextTargetVolume = getYouTubeDeckTargetVolume(nextDeck);
    nextPlayer.setVolume(fadeDurationMs > 0 ? 0 : nextTargetVolume);
    nextPlayer.playVideo();

    const finishHandoff = () => {
      if (ytCrossfadeTimerRef.current !== null) {
        window.clearInterval(ytCrossfadeTimerRef.current);
        ytCrossfadeTimerRef.current = null;
      }
      oldPlayer?.setVolume(0);

      const nextItem = ytQueueRef.current[ytAutoIndexRef.current];
      if (nextItem) {
        ytQueuedDecksRef.current[endedDeck] = true;
        assignYouTubeToDeck(endedDeck, nextItem);
        // Only a real IFrame API CUED event can mark this deck ready for the next handoff.
        if (endedDeck === 'A') ytReadyARef.current = false;
        else ytReadyBRef.current = false;
        ytAutoIndexRef.current += 1;
      } else {
        ytQueuedDecksRef.current[endedDeck] = false;
        if (endedDeck === 'A') ytReadyARef.current = false;
        else ytReadyBRef.current = false;
      }

      // Some ended events are suppressed when the old video is replaced; avoid a stale guard.
      if (ytTransitionGuardTimerRef.current !== null) window.clearTimeout(ytTransitionGuardTimerRef.current);
      ytTransitionGuardTimerRef.current = window.setTimeout(() => {
        if (ytTransitioningFromRef.current === endedDeck) ytTransitioningFromRef.current = null;
        ytTransitionGuardTimerRef.current = null;
      }, 2500);
    };

    if (fadeDurationMs <= 0) {
      finishHandoff();
      return;
    }

    const fadeStartedAt = Date.now();
    if (ytCrossfadeTimerRef.current !== null) window.clearInterval(ytCrossfadeTimerRef.current);
    ytCrossfadeTimerRef.current = window.setInterval(() => {
      const progress = Math.min(1, (Date.now() - fadeStartedAt) / fadeDurationMs);
      oldPlayer?.setVolume(Math.round(oldTargetVolume * (1 - progress)));
      nextPlayer.setVolume(Math.round(nextTargetVolume * progress));
      if (progress >= 1) finishHandoff();
    }, 120);
  };

  useEffect(() => {
    if (!ytAutoDjActive) return;

    const watchTrackEnd = () => {
      if (!ytAutoDjActiveRef.current || ytTransitioningFromRef.current) return;
      const currentDeck = ytCurrentAutoDeckRef.current;
      const nextDeck: 'A' | 'B' = currentDeck === 'A' ? 'B' : 'A';
      const currentIsPlaying = currentDeck === 'A' ? ytPlayingA : ytPlayingB;
      const currentPlayer = currentDeck === 'A' ? ytPlayerARef.current : ytPlayerBRef.current;
      if (!currentIsPlaying || !currentPlayer) return;

      const duration = currentPlayer.getDuration?.() || 0;
      const currentTime = currentPlayer.getCurrentTime?.() || 0;
      if (!Number.isFinite(duration) || !Number.isFinite(currentTime) || duration < 12) return;
      const remaining = duration - currentTime;
      if (remaining <= 0 || remaining > 8.5) return;

      const nextReady = nextDeck === 'A' ? ytReadyARef.current : ytReadyBRef.current;
      const nextQueued = ytQueuedDecksRef.current[nextDeck];
      if (nextReady) {
        startAutoDJHandoff(nextDeck);
      } else if (nextQueued) {
        ytPendingHandoffDeckRef.current = nextDeck;
      }
    };

    const timer = window.setInterval(watchTrackEnd, 350);
    return () => window.clearInterval(timer);
  }, [ytAutoDjActive, ytPlayerReadyA, ytPlayerReadyB, ytPlayingA, ytPlayingB, crossfader, volA, volB]);

  const handleYouTubePlayerState = (deck: 'A' | 'B', state: number) => {
    const isPlaying = state === 1;
    if (deck === 'A') {
      setYtPlayingA(isPlaying);
      if (ytVideoIdARef.current) setPlayingA(isPlaying);
    } else {
      setYtPlayingB(isPlaying);
      if (ytVideoIdBRef.current) setPlayingB(isPlaying);
    }

    if (state === 5 && ytAutoDjActiveRef.current) {
      // Ignore CUED events from an old/manual video; only queued Auto DJ tracks can become standby.
      if (ytQueuedDecksRef.current[deck]) {
        if (deck === 'A') ytReadyARef.current = true;
        else ytReadyBRef.current = true;
        if (ytPendingHandoffDeckRef.current === deck) {
          startAutoDJHandoff(deck);
        }
      }
      return;
    }

    if (state !== 0 || !ytAutoDjActiveRef.current) return;
    if (ytTransitioningFromRef.current === deck) {
      ytTransitioningFromRef.current = null;
      if (ytTransitionGuardTimerRef.current !== null) window.clearTimeout(ytTransitionGuardTimerRef.current);
      ytTransitionGuardTimerRef.current = null;
      return;
    }
    const nextDeck: 'A' | 'B' = deck === 'A' ? 'B' : 'A';
    const nextReady = nextDeck === 'A' ? ytReadyARef.current : ytReadyBRef.current;
    const nextQueued = ytQueuedDecksRef.current[nextDeck];

    if (nextReady) {
      startAutoDJHandoff(nextDeck);
      return;
    }

    if (nextQueued) {
      ytPendingHandoffDeckRef.current = nextDeck;
      setYtSearchError(isRtlAr ? 'جارٍ تجهيز المقطع التالي قبل التبديل...' : 'Preparing the next video before handoff...');
      return;
    }

    ytAutoDjActiveRef.current = false;
    setYtAutoDjActive(false);
    ytPendingHandoffDeckRef.current = null;
    setYtSearchError(isRtlAr ? 'انتهت قائمة Auto DJ.' : 'Auto DJ queue completed.');
  };

  const fileInputARef = useRef<HTMLInputElement | null>(null);
  const fileInputBRef = useRef<HTMLInputElement | null>(null);

  // Listen for remote audio output claims (Single Active Audio Output)
  useEffect(() => {
    const handleRemoteClaim = () => {
      deckAEngine.pause();
      deckBEngine.pause();
      ytPlayerARef.current?.pauseVideo();
      ytPlayerBRef.current?.pauseVideo();
      setPlayingA(false);
      setPlayingB(false);
      setYtPlayingA(false);
      setYtPlayingB(false);
    };
    window.addEventListener('dj-remote-audio-claimed', handleRemoteClaim);
    return () => {
      window.removeEventListener('dj-remote-audio-claimed', handleRemoteClaim);
    };
  }, []);

  // Subscribe to Deck A & Deck B updates
  useEffect(() => {
    const syncDecks = () => {
      if (!ytVideoIdARef.current) {
        setSongA(deckAEngine.currentTrack);
        setPlayingA(deckAEngine.isPlaying);
        setPosAMs(deckAEngine.currentTimeMs);
        setDurAMs(deckAEngine.durationMs);
        setSpeedA(deckAEngine.pitch);
        setLoopA(deckAEngine.loopBeats > 0);
      }
      if (!ytVideoIdBRef.current) {
        setSongB(deckBEngine.currentTrack);
        setPlayingB(deckBEngine.isPlaying);
        setPosBMs(deckBEngine.currentTimeMs);
        setDurBMs(deckBEngine.durationMs);
        setSpeedB(deckBEngine.pitch);
        setLoopB(deckBEngine.loopBeats > 0);
      }
    };
    const unsubA = deckAEngine.subscribe(syncDecks);
    const unsubB = deckBEngine.subscribe(syncDecks);
    const timer = window.setInterval(syncDecks, 180);
    return () => {
      unsubA();
      unsubB();
      window.clearInterval(timer);
    };
  }, []);

  // Apply crossfader law to Deck A & Deck B
  useEffect(() => {
    const gainA = crossfader <= 0 ? 1 : Math.max(0, 1 - crossfader);
    const gainB = crossfader >= 0 ? 1 : Math.max(0, 1 + crossfader);
    deckAEngine.setDeckVolume(volA);
    deckBEngine.setDeckVolume(volB);
    deckAEngine.setCrossfadeVolume(gainA);
    deckBEngine.setCrossfadeVolume(gainB);
    ytPlayerARef.current?.setVolume(Math.round(volA * gainA * 100));
    ytPlayerBRef.current?.setVolume(Math.round(volB * gainB * 100));
  }, [crossfader, volA, volB]);

  // Handle external load requests from Library / Online Music
  useEffect(() => {
    if (!externalLoadRequest) return;
    loadToDeck(externalLoadRequest.deck, externalLoadRequest.song);
    onClearExternalLoad?.();
  }, [externalLoadRequest]);

  const loadToDeck = (deck: 'A' | 'B', item: AudioItem) => {
    onPauseMainPlayer();
    if (deck === 'A') {
      ytPlayerARef.current?.stopVideo();
      setYtVideoIdA(null);
      setYtMetaA(null);
      setYtPlayingA(false);
      ytReadyARef.current = false;
      deckAEngine.loadTrack(item);
      setSongA(item);
      setPosAMs(0);
    } else {
      ytPlayerBRef.current?.stopVideo();
      setYtVideoIdB(null);
      setYtMetaB(null);
      setYtPlayingB(false);
      ytReadyBRef.current = false;
      deckBEngine.loadTrack(item);
      setSongB(item);
      setPosBMs(0);
    }
    setPickerDeck(null);
  };

  const handleLocalFilePick = async (deck: 'A' | 'B', e: React.ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files;
    if (!files || files.length === 0) return;
    const file = files[0];
    if (onImportFiles) {
      await onImportFiles(files);
    }
    const uri = URL.createObjectURL(file);
    const item: AudioItem = {
      id: `dj_${deck}_${Date.now()}`,
      title: file.name.replace(/\.[^/.]+$/, ''),
      artist: `Deck ${deck} Local`,
      album: 'DJ Studio',
      duration: 0,
      uri,
      addedDate: Date.now()
    };
    loadToDeck(deck, item);
  };

  const togglePlayDeck = (deck: 'A' | 'B') => {
    onPauseMainPlayer();
    if (deck === 'A') {
      if (ytVideoIdARef.current) {
        if (ytPlayingA) {
          ytPlayerARef.current?.pauseVideo();
          setYtPlayingA(false);
          setPlayingA(false);
        } else if (ytPlayerARef.current) {
          ytPlayerARef.current.playVideo();
          setYtPlayingA(true);
          setPlayingA(true);
        }
        return;
      }
      if (!deckAEngine.currentTrack && tracks.length > 0) {
        loadToDeck('A', tracks[0]);
      }
      if (deckAEngine.isPlaying) {
        deckAEngine.pause();
        setPlayingA(false);
      } else {
        void deckAEngine.play();
        setPlayingA(true);
        void cloudSyncService.claimWebAudioOutput({
          isPlaying: true,
          currentTrack: deckAEngine.currentTrack || tracks[0] || null,
          positionMs: deckAEngine.currentTimeMs
        });
      }
    } else {
      if (ytVideoIdBRef.current) {
        if (ytPlayingB) {
          ytPlayerBRef.current?.pauseVideo();
          setYtPlayingB(false);
          setPlayingB(false);
        } else if (ytPlayerBRef.current) {
          ytPlayerBRef.current.playVideo();
          setYtPlayingB(true);
          setPlayingB(true);
        }
        return;
      }
      if (!deckBEngine.currentTrack && tracks.length > 0) {
        loadToDeck('B', tracks[Math.min(1, tracks.length - 1)]);
      }
      if (deckBEngine.isPlaying) {
        deckBEngine.pause();
        setPlayingB(false);
      } else {
        void deckBEngine.play();
        setPlayingB(true);
        void cloudSyncService.claimWebAudioOutput({
          isPlaying: true,
          currentTrack: deckBEngine.currentTrack || tracks[0] || null,
          positionMs: deckBEngine.currentTimeMs
        });
      }
    }
  };

  const triggerPad = (pad: SamplePad) => {
    setActivePadId(pad.id);
    void samplerEngine.triggerPad(pad);
    window.setTimeout(() => {
      setActivePadId((prev) => (prev === pad.id ? null : prev));
    }, 180);
  };

  const toggleMic = async () => {
    const enabled = await micEngine.toggleMic();
    setMicActive(enabled);
  };

  const toggleMasterRecord = async () => {
    if (!micEngine.isMicEnabled) {
      const ok = await micEngine.toggleMic(true);
      setMicActive(ok);
    }
    if (isRecording) {
      micEngine.stopRecordingAndDownload('DJ_Studio_Mix');
      setIsRecording(false);
    } else {
      const started = micEngine.startRecording();
      setIsRecording(started);
    }
  };

  const formatMs = (ms: number) => {
    const sec = Math.max(0, Math.floor((ms || 0) / 1000));
    const m = Math.floor(sec / 60);
    const s = Math.floor(sec % 60);
    return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
  };

  const visiblePads = (samplerEngine.pads[activePadBank] || []).slice(0, 16);
  const eqFreqLabels = ['31', '62', '125', '250', '500', '1k', '2k', '4k', '8k', '16k'];

  return (
    <div
      data-testid="dj-mixer-full-viewport"
      data-theme-mode={mixerTheme.isDark ? 'dark' : 'light'}
      className="dj-mixer-themed flex-1 h-full w-full overflow-y-auto lg:overflow-y-auto lg:overflow-x-hidden grid grid-cols-1 lg:grid-cols-12 gap-3 p-3 select-none"
      style={mixerThemeStyle}
    >
      {/* Hidden local file inputs */}
      <input
        ref={fileInputARef}
        type="file"
        accept="audio/*"
        className="hidden"
        onChange={(e) => void handleLocalFilePick('A', e)}
      />
      <input
        ref={fileInputBRef}
        type="file"
        accept="audio/*"
        className="hidden"
        onChange={(e) => void handleLocalFilePick('B', e)}
      />

      <section data-testid="youtube-dj-console" className="lg:col-span-12 rounded-2xl border border-red-500/25 bg-slate-900/95 p-3 shadow-lg">
        <div className="flex flex-col xl:flex-row gap-2">
          <div className="flex flex-1 min-w-0 gap-2">
            <input type="text" value={ytQuery} maxLength={160}
              onChange={(event) => setYtQuery(event.target.value)}
              onKeyDown={(event) => { if (event.key === 'Enter') void searchYouTube(); }}
              placeholder={isRtlAr ? 'ابحث باسم الأغنية أو الصق رابط YouTube...' : 'Search a song or paste a YouTube link...'}
              className="flex-1 min-w-0 bg-slate-950 border border-slate-700 rounded-lg px-3 py-2 text-sm text-white placeholder-slate-500 focus:outline-none focus:border-red-400"
              aria-label={isRtlAr ? 'بحث يوتيوب' : 'YouTube search'} />
            <button type="button" onClick={() => void searchYouTube()} disabled={ytSearchLoading || !ytQuery.trim()}
              className="px-4 py-2 rounded-lg bg-red-600 hover:bg-red-500 disabled:opacity-50 text-white text-xs font-extrabold whitespace-nowrap">
              {ytSearchLoading ? (isRtlAr ? 'بحث...' : 'Searching...') : (isRtlAr ? 'بحث يوتيوب' : 'Search YouTube')}
            </button>
          </div>
          <div className="flex gap-2">
            <select value={ytAutomationMode} onChange={(event) => setYtAutomationMode(event.target.value as typeof ytAutomationMode)}
              className="flex-1 bg-slate-950 border border-slate-700 rounded-lg px-2 py-2 text-xs text-white">
              <option value="manual">{isRtlAr ? 'يدوي: اختر الديك' : 'Manual: choose deck'}</option>
              <option value="auto-a">{isRtlAr ? 'تعيين تلقائي للديك A' : 'Auto assign Deck A'}</option>
              <option value="auto-b">{isRtlAr ? 'تعيين تلقائي للديك B' : 'Auto assign Deck B'}</option>
              <option value="fill-both">{isRtlAr ? 'ملء الديكين بالتتابع' : 'Auto fill both decks'}</option>
              <option value="auto-dj">{isRtlAr ? 'Auto DJ: التبديل بين A وB' : 'Auto DJ: alternate A / B'}</option>
              <option value="mix-both">{isRtlAr ? 'تشغيل ومزج الديكين' : 'Two-deck mix'}</option>
            </select>
            {(ytAutomationMode === 'manual' || ytAutomationMode === 'mix-both') && (
              <select value={ytTargetDeck} onChange={(event) => setYtTargetDeck(event.target.value as 'A' | 'B')}
                className="bg-slate-950 border border-slate-700 rounded-lg px-2 py-2 text-xs text-white">
                <option value="A">Deck A</option><option value="B">Deck B</option>
              </select>
            )}
          </div>
        </div>
        {ytSearchError && (
          <div role="status" className="mt-2 flex flex-wrap items-center gap-2 text-xs text-amber-300">
            <span>{ytSearchError}</span>
            {ytSearchFallbackUrl && (
              <a href={ytSearchFallbackUrl} target="_blank" rel="noopener noreferrer"
                className="rounded-lg border px-2.5 py-1.5 font-bold underline underline-offset-2"
                style={{ borderColor: 'var(--dj-mixer-primary)', color: 'var(--dj-mixer-primary)' }}>
                {isRtlAr ? 'افتح نتائج YouTube' : 'Open YouTube results'}
              </a>
            )}
          </div>
        )}
        {ytResults.length > 0 && (
          <div className="mt-3 grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-2 max-h-52 overflow-y-auto pr-1">
            {ytResults.map((item) => (
              <div key={item.id} className="min-w-0 flex gap-2 rounded-xl bg-slate-950 border border-slate-800 p-2">
                {item.thumbnail ? <img src={item.thumbnail} alt="" className="w-16 h-12 rounded object-cover shrink-0" loading="lazy" /> : null}
                <div className="min-w-0 flex-1">
                  <div className="text-[11px] font-bold text-white leading-snug line-clamp-2">{item.title}</div>
                  <div className="text-[10px] text-slate-400 truncate mt-1">{item.channel}</div>
                  <div className="flex flex-wrap gap-1 mt-2">
                    {(ytAutomationMode === 'manual' || ytAutomationMode === 'mix-both') ? (
                      <>
                        <button type="button" onClick={() => assignYouTubeToDeck('A', item)} className="px-2 py-1 rounded bg-cyan-600/25 text-cyan-200 text-[10px] font-bold">Load A</button>
                        <button type="button" onClick={() => assignYouTubeToDeck('B', item)} className="px-2 py-1 rounded bg-pink-600/25 text-pink-200 text-[10px] font-bold">Load B</button>
                      </>
                    ) : (
                      <button type="button" onClick={() => selectYouTubeResult(item)} className="px-2 py-1 rounded bg-red-600/25 hover:bg-red-600/40 text-red-200 text-[10px] font-bold">
                        {ytAutomationMode === 'auto-a' ? 'Load to A' : ytAutomationMode === 'auto-b' ? 'Load to B' : ytAutomationMode === 'fill-both' ? ('Fill Deck ' + ytFillNextDeck) : (isRtlAr ? 'إضافة لقائمة Auto DJ' : 'Add to Auto DJ')}
                      </button>
                    )}
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}
        <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-800 pt-2">
          <div className="text-[10px] text-slate-400">
            {isRtlAr ? 'التشغيل داخل مشغلات YouTube الرسمية الظاهرة. مستوى الصوت والكروس فيدر يعملان؛ مؤثرات EQ والسرعة تعمل مع الملفات المحلية فقط.' : 'Playback uses the visible official YouTube players. Deck gain and crossfader work; DSP, EQ and pitch remain for local audio.'}
          </div>
          <div className="flex flex-wrap gap-2">
            {ytAutomationMode === 'auto-dj' && <button type="button" onClick={startAutoDJ} disabled={ytQueue.length === 0 || ytAutoDjActive} className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-white text-xs font-extrabold">{isRtlAr ? 'ابدأ Auto DJ' : 'Start Auto DJ'}</button>}
            {ytAutomationMode === 'mix-both' && <button type="button" onClick={playBothYouTubeDecks} disabled={!ytVideoIdA || !ytVideoIdB} className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 disabled:opacity-50 text-white text-xs font-extrabold">{isRtlAr ? 'تشغيل الديكين' : 'Play both decks'}</button>}
            {ytAutoDjActive && <button type="button" onClick={stopAutoDJ} className="px-3 py-1.5 rounded-lg bg-amber-600 hover:bg-amber-500 text-white text-xs font-extrabold">{isRtlAr ? 'إيقاف Auto DJ' : 'Stop Auto DJ'}</button>}
            <span className="px-2 py-1.5 rounded-lg bg-slate-950 text-slate-300 text-[10px]">{isRtlAr ? 'قائمة Auto DJ: ' : 'Auto DJ queue: '}{ytQueue.length}</span>
            <button type="button" onClick={() => { if (!ytAutoDjActive) { ytQueueRef.current = []; setYtQueue([]); } }} disabled={ytAutoDjActive || ytQueue.length === 0} className="px-2 py-1.5 rounded-lg bg-slate-800 disabled:opacity-40 text-slate-300 text-[10px] font-bold">{isRtlAr ? 'مسح القائمة' : 'Clear queue'}</button>
          </div>
        </div>
        {ytQueue.length > 0 && <div className="mt-2 flex gap-2 overflow-x-auto">{ytQueue.slice(0, 8).map((item, index) => <span key={item.id + '-' + index} className="max-w-52 shrink-0 truncate rounded bg-slate-950 px-2 py-1 text-[10px] text-slate-300">{index + 1}. {item.title}</span>)}</div>}

        <div className="mt-4 rounded-xl border border-slate-700 bg-slate-950/60 p-3" data-testid="daily-dj-schedule">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <div className="min-w-0">
              <div className="text-sm font-extrabold text-white">{isRtlAr ? 'جدول DJ اليومي حسب الحالة والوقت' : 'Daily Auto DJ schedule'}</div>
              <p className="mt-1 text-[10px] leading-relaxed text-slate-400">
                {isRtlAr
                  ? 'اكتب الحالة وحدد وقت البداية والنهاية. الافتراضي إنجليزي وأفرو وأغاني جنوب سودانية وشرق أفريقية؛ اكتب «عربي» أو Arabic داخل الوصف لطلب الموسيقى العربية.'
                  : 'Describe each situation and set its start/end time. Default search is English, Afrobeats, South Sudanese and East African music. Include “Arabic” or “عربي” in a block to request Arabic songs.'}
              </p>
            </div>
            <span className="rounded-full border border-slate-700 px-2 py-1 text-[10px] text-slate-300">
              {isRtlAr ? 'يتكرر يوميًا حسب توقيت الجهاز' : 'Repeats daily · device local time'}
            </span>
          </div>

          <div className="mt-3 space-y-2">
            {dailyDJSchedule.map((block, index) => (
              <div key={block.id} className="grid grid-cols-1 gap-2 rounded-lg border border-slate-800 bg-slate-900/70 p-2 md:grid-cols-[108px_108px_minmax(0,1fr)_auto] md:items-center">
                <label className="flex items-center gap-2 text-[10px] text-slate-400">
                  <span className="w-9 shrink-0">{isRtlAr ? 'من' : 'From'}</span>
                  <input type="time" value={block.startTime} disabled={dailyDJEnabled}
                    onChange={(event) => updateDailyDJBlock(block.id, { startTime: event.target.value })}
                    className="min-w-0 w-full rounded-md border border-slate-700 bg-slate-950 px-2 py-1.5 text-xs text-white disabled:opacity-60" />
                </label>
                <label className="flex items-center gap-2 text-[10px] text-slate-400">
                  <span className="w-9 shrink-0">{isRtlAr ? 'إلى' : 'To'}</span>
                  <input type="time" value={block.endTime} disabled={dailyDJEnabled}
                    onChange={(event) => updateDailyDJBlock(block.id, { endTime: event.target.value })}
                    className="min-w-0 w-full rounded-md border border-slate-700 bg-slate-950 px-2 py-1.5 text-xs text-white disabled:opacity-60" />
                </label>
                <input type="text" value={block.description} maxLength={100} disabled={dailyDJEnabled}
                  onChange={(event) => updateDailyDJBlock(block.id, { description: event.target.value })}
                  placeholder={isRtlAr ? 'مثال: عيد ميلاد، موسيقى هادئة، أفرو...' : 'Example: birthday party, chill morning, Afrobeat...'}
                  className="min-w-0 w-full rounded-md border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white placeholder-slate-500 disabled:opacity-60" />
                <button type="button" onClick={() => setDailyDJSchedule((current) => current.filter((item) => item.id !== block.id))}
                  disabled={dailyDJEnabled || dailyDJSchedule.length <= 1}
                  aria-label={isRtlAr ? 'حذف الفترة' : 'Remove time block'}
                  className="rounded-md border border-rose-500/30 px-2.5 py-2 text-[10px] font-bold text-rose-300 disabled:opacity-40">
                  {isRtlAr ? 'حذف' : 'Remove'}
                </button>
                <span className="md:col-span-4 text-[9px] text-slate-500">{isRtlAr ? `الفترة ${index + 1}` : `Block ${index + 1}`}</span>
              </div>
            ))}
          </div>

          <div className="mt-3 flex flex-wrap items-center gap-2">
            <button type="button" onClick={addDailyDJBlock} disabled={dailyDJEnabled || dailyDJSchedule.length >= 24}
              className="rounded-lg border border-slate-600 px-3 py-2 text-[10px] font-bold text-slate-200 disabled:opacity-40">
              {isRtlAr ? '+ إضافة فترة' : '+ Add time block'}
            </button>
            {!dailyDJEnabled ? (
              <button type="button" onClick={startDailyDJSchedule}
                className="rounded-lg bg-emerald-600 px-4 py-2 text-[10px] font-extrabold text-white hover:bg-emerald-500">
                {isRtlAr ? 'تشغيل الجدول اليومي' : 'Start daily schedule'}
              </button>
            ) : (
              <button type="button" onClick={stopDailyDJSchedule}
                className="rounded-lg bg-amber-600 px-4 py-2 text-[10px] font-extrabold text-white hover:bg-amber-500">
                {isRtlAr ? 'إيقاف الجدول' : 'Stop schedule'}
              </button>
            )}
            {dailyDJEnabled && <span className="rounded-full bg-emerald-500/15 px-2 py-1 text-[10px] font-bold text-emerald-300">{isRtlAr ? 'الجدول مفعّل' : 'Schedule active'}</span>}
          </div>

          {validateDailyDJSchedule(dailyDJSchedule) && (
            <div role="alert" className="mt-2 text-[10px] text-amber-300">
              {isRtlAr ? 'تأكد من أن كل فترة لها وصف صحيح، وأن أوقاتها لا تتداخل.' : validateDailyDJSchedule(dailyDJSchedule)}
            </div>
          )}
          {dailyDJStatus && <div role="status" className="mt-2 rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-[10px] text-slate-200">{dailyDJStatus}</div>}
          <p className="mt-2 text-[9px] leading-relaxed text-slate-500">
            {isRtlAr
              ? 'مهم: اترك صفحة DJ مفتوحة والجهاز مستيقظًا. الجدول يعمل من المتصفح، وليس أثناء إغلاق الصفحة أو إيقاف الجهاز.'
              : 'Keep the DJ page open and the device awake. The browser schedule cannot run while the page is closed or the device is asleep.'}
          </p>
        </div>

      </section>

      {/* ==================== DECK A (LEFT 4 COLS) ==================== */}
      <div
        data-testid="dj-deck-a-panel"
        className="lg:col-span-4 h-full min-h-[500px] lg:min-h-0 bg-slate-900/95 border border-cyan-500/35 rounded-2xl p-3 flex flex-col justify-between gap-2.5 overflow-y-auto overflow-x-hidden shadow-xl"
      >
        {/* Deck A Header & Track Loader */}
        <div className="flex items-center justify-between gap-2 bg-slate-950/90 border border-slate-800 rounded-xl px-3 py-2 shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <span className="px-2.5 py-1 rounded-lg bg-cyan-500/20 border border-cyan-400/50 text-cyan-300 font-black text-xs whitespace-nowrap shrink-0">
              DECK A
            </span>
            <div className="min-w-0">
              <div className="text-xs font-extrabold text-white truncate">
                {songA ? songA.title : isRtlAr ? 'اختر مقطعاً لـ Deck A' : 'Load Track to Deck A'}
              </div>
              <div className="text-[11px] text-cyan-300/90 font-mono truncate">
                {ytMetaA ? (isRtlAr ? 'مشغل YouTube الرسمي' : 'Official YouTube player') : (formatMs(posAMs) + ' / ' + formatMs(durAMs) + ' • ' + ((deckAEngine.currentBpm || 128) * speedA).toFixed(1) + ' BPM')}
              </div>
            </div>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              onClick={() => setPickerDeck(pickerDeck === 'A' ? null : 'A')}
              className="px-2.5 py-1.5 rounded-lg bg-cyan-600/25 hover:bg-cyan-600/40 border border-cyan-500/50 text-cyan-200 text-xs font-bold transition"
            >
              {isRtlAr ? 'المكتبة' : 'Library'}
            </button>
            <button
              onClick={() => fileInputARef.current?.click()}
              className="p-2 rounded-lg bg-slate-800 hover:bg-slate-700 border border-slate-700 text-cyan-300 transition"
              title={isRtlAr ? 'فتح ملف صوتي' : 'Open Audio File'}
            >
              <FolderOpen className="w-4 h-4" />
            </button>
          </div>
        </div>

        <div className="shrink-0 rounded-xl border border-cyan-500/30 bg-slate-950/90 p-2">
          <YouTubeDeckEmbed deck="A" videoId={ytVideoIdA} playRequest={ytPlayRequestA}
            onReady={(player) => {
              ytPlayerARef.current = player;
              setYtPlayerReadyA(true);
              const gain = crossfader <= 0 ? 1 : Math.max(0, 1 - crossfader);
              player.setVolume(Math.round(volA * gain * 100));
            }}
            onStateChange={(state) => handleYouTubePlayerState('A', state)}
            onError={(code, message) => setYtSearchError(message
              ? (isRtlAr ? ('تعذر تهيئة مشغل Deck A: ' + message) : ('Deck A initialization failed: ' + message))
              : (isRtlAr ? ('تعذر تشغيل فيديو Deck A (رمز ' + code + ').') : ('Deck A YouTube player error (' + code + ').')))} />
          {ytMetaA ? <div className="mt-1 truncate text-[10px] font-bold text-cyan-200">{ytMetaA.title} · {ytMetaA.authorName}</div> : <div className="mt-1 text-[10px] text-slate-500">{isRtlAr ? 'اختر نتيجة من البحث لتحميل Deck A.' : 'Choose a search result above to load Deck A.'}</div>}
        </div>
        {/* Deck A Jog Wheel + Pitch/Tempo Fader */}
        <div className="flex items-center justify-around gap-3 py-1 flex-1 min-h-[140px]">
          <div
            onClick={() => togglePlayDeck('A')}
            className={`relative w-32 h-32 xl:w-36 xl:h-36 rounded-full border-4 cursor-pointer flex items-center justify-center transition-transform shrink-0 ${
              playingA
                ? 'border-cyan-400 shadow-[0_0_28px_rgba(34,211,238,0.45)] animate-spin'
                : 'border-slate-700 hover:border-cyan-500/60'
            }`}
            style={{ animationDuration: `${Math.max(1.2, 3.2 / speedA)}s` }}
            title={playingA ? 'Click to Pause Deck A' : 'Click to Play Deck A'}
          >
            <div className="w-24 h-24 xl:w-28 xl:h-28 rounded-full bg-gradient-to-br from-slate-900 via-slate-950 to-cyan-950 border border-slate-700 flex items-center justify-center">
              <div className="w-10 h-10 rounded-full bg-cyan-500/20 border border-cyan-400 flex items-center justify-center">
                <Disc className="w-5 h-5 text-cyan-300" />
              </div>
            </div>
          </div>

          {/* Pitch / Tempo Fader Card */}
          <div className="flex flex-col items-center justify-center gap-1.5 bg-slate-950/85 border border-slate-800 rounded-xl px-3 py-2.5 min-w-[115px]">
            <div className="flex items-center justify-between w-full">
              <span className="text-[10px] text-slate-300 font-extrabold tracking-wider">
                {isRtlAr ? 'السرعة' : 'TEMPO'}
              </span>
              <button
                disabled={Boolean(ytVideoIdA)}
                onClick={() => {
                  setSpeedA(1);
                  deckAEngine.setPitch(1);
                }}
                className="text-[9px] px-1.5 py-0.5 rounded bg-slate-800 hover:bg-slate-700 text-cyan-300 font-mono"
                title={isRtlAr ? 'إعادة السرعة إلى 100%' : 'Reset Tempo to 100%'}
              >
                100%
              </button>
            </div>
            <input
              type="range"
              min={0.5}
              max={1.5}
              step={0.01}
              value={speedA}
              disabled={Boolean(ytVideoIdA)}
              onChange={(e) => {
                const v = Number(e.target.value);
                setSpeedA(v);
                deckAEngine.setPitch(v);
              }}
              className="w-24 accent-cyan-400 h-2 cursor-pointer"
            />
            <span className="text-xs font-mono font-bold text-cyan-300">
              {(speedA * 100).toFixed(0)}%
            </span>
          </div>
        </div>

        {/* Deck A Seekbar with Time Readouts */}
        <div className="flex items-center gap-2 bg-slate-950/90 border border-slate-800/80 rounded-xl px-3 py-1.5 shrink-0">
          <span className="text-[10px] font-mono text-cyan-300 w-9">{formatMs(posAMs)}</span>
          <input
            type="range"
            min={0}
            max={durAMs > 0 ? durAMs : 100000}
            step={250}
            value={posAMs}
            onChange={(e) => {
              const t = Number(e.target.value);
              setPosAMs(t);
              deckAEngine.seekTo(t);
            }}
            className="flex-1 accent-cyan-400 h-2 cursor-pointer"
          />
          <span className="text-[10px] font-mono text-slate-400 w-9 text-right">{formatMs(durAMs)}</span>
        </div>

        {/* Deck A Transport & Hot Cues */}
        <div className="grid grid-cols-5 gap-1.5 shrink-0">
          <button
            onClick={() => togglePlayDeck('A')}
            className={`py-2 rounded-xl font-extrabold text-xs flex items-center justify-center gap-1 transition ${
              playingA
                ? 'bg-cyan-400 text-slate-950 shadow-md'
                : 'bg-cyan-500/25 border border-cyan-400/50 text-cyan-200 hover:bg-cyan-500/40'
            }`}
          >
            {playingA ? <Pause className="w-3.5 h-3.5 fill-current" /> : <Play className="w-3.5 h-3.5 fill-current" />}
            <span>{playingA ? (isRtlAr ? 'إيقاف' : 'PAUSE') : (isRtlAr ? 'تشغيل' : 'PLAY')}</span>
          </button>

          <button
            onClick={() => {
              if (deckAEngine.cuePositionMs === 0) {
                deckAEngine.setCue();
              } else {
                deckAEngine.cue();
              }
            }}
            className="py-2 rounded-xl bg-amber-500/20 hover:bg-amber-500/35 border border-amber-500/50 text-amber-300 text-xs font-extrabold transition"
          >
            {isRtlAr ? 'كيو CUE' : 'CUE'}
          </button>

          <button
            onClick={() => {
              if (!deckAEngine.syncTo(deckBEngine).success) {
                setSpeedA(speedB);
                deckAEngine.setPitch(speedB);
              }
            }}
            className="py-2 rounded-xl bg-blue-500/20 hover:bg-blue-500/35 border border-blue-500/50 text-blue-300 text-xs font-extrabold transition"
          >
            {isRtlAr ? 'مزامنة' : 'SYNC'}
          </button>

          <button
            onClick={() => {
              const nextBeats = loopA ? 0 : 4;
              deckAEngine.setLoopBeats(nextBeats);
              setLoopA(nextBeats > 0);
            }}
            className={`py-2 rounded-xl text-xs font-extrabold border transition ${
              loopA
                ? 'bg-emerald-400 text-slate-950 border-emerald-300'
                : 'bg-slate-800 hover:bg-slate-700 text-slate-200 border-slate-700'
            }`}
          >
            {isRtlAr ? 'تكرار' : 'LOOP'}
          </button>

          <button
            onClick={() => {
              deckAEngine.seekTo(0);
              setPosAMs(0);
            }}
            className="py-2 rounded-xl bg-slate-800 hover:bg-slate-700 border border-slate-700 text-slate-200 flex items-center justify-center transition"
            title={isRtlAr ? 'إعادة للبداية' : 'Restart Track'}
          >
            <RotateCcw className="w-4 h-4" />
          </button>
        </div>

        {/* Deck A 3-Band EQ + Channel Volume */}
        <div className="grid grid-cols-4 gap-2 bg-slate-950/90 border border-slate-800 rounded-xl p-2.5 shrink-0">
          {[
            { label: isRtlAr ? 'باص' : 'BASS', val: bassA, set: (v: number) => setBassA(v), unit: 'dB' },
            { label: isRtlAr ? 'ميد' : 'MID', val: midA, set: (v: number) => setMidA(v), unit: 'dB' },
            { label: isRtlAr ? 'تريبل' : 'HIGH', val: highA, set: (v: number) => setHighA(v), unit: 'dB' },
            { label: isRtlAr ? 'الصوت' : 'GAIN', val: Math.round(volA * 100), set: (v: number) => setVolA(v / 100), min: 0, max: 100, unit: '%' }
          ].map((ctrl) => (
            <div key={ctrl.label} className="flex flex-col items-center gap-1">
              <div className="flex items-center justify-between w-full px-0.5">
                <span className="text-[10px] font-extrabold text-slate-300">{ctrl.label}</span>
                <span className="text-[10px] font-mono font-bold text-cyan-300">
                  {ctrl.val > 0 && ctrl.unit === 'dB' ? `+${ctrl.val}` : ctrl.val}
                </span>
              </div>
              <input
                type="range"
                min={ctrl.min ?? -12}
                max={ctrl.max ?? 12}
                step={1}
                value={ctrl.val}
                onDoubleClick={() => ctrl.set(ctrl.unit === '%' ? 100 : 0)}
                onChange={(e) => ctrl.set(Number(e.target.value))}
                className="w-full accent-cyan-400 h-2 cursor-pointer"
              />
            </div>
          ))}
        </div>
      </div>

      {/* ==================== CENTER MIXER, EQ, FX & SAMPLER PADS (CENTER 4 COLS) ==================== */}
      <div
        data-testid="dj-center-mixer-panel"
        className="lg:col-span-4 h-full min-h-[520px] lg:min-h-0 bg-slate-900/95 border border-purple-500/35 rounded-2xl p-3 flex flex-col justify-between gap-2 overflow-hidden shadow-xl"
      >
        {/* Top Row: Master Console Header + Mic + Record */}
        <div className="flex items-center justify-between gap-2 bg-slate-950/90 border border-slate-800 rounded-xl px-3 py-2 shrink-0">
          <div className="flex items-center gap-2 min-w-0">
            <Sliders className="w-4 h-4 text-purple-400 shrink-0" />
            <span className="text-xs font-extrabold tracking-wider text-white truncate">
              {isRtlAr ? 'وحدة المزج الاحترافية' : 'PRO MIXER CONSOLE'}
            </span>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              onClick={() => void toggleMic()}
              className={`px-2.5 py-1 rounded-lg text-xs font-extrabold flex items-center gap-1 border transition ${
                micActive
                  ? 'bg-emerald-500/25 border-emerald-400 text-emerald-200'
                  : 'bg-slate-800 hover:bg-slate-700 border-slate-700 text-slate-200'
              }`}
            >
              {micActive ? <Mic className="w-3.5 h-3.5" /> : <MicOff className="w-3.5 h-3.5" />}
              <span>{isRtlAr ? 'مايك' : 'MIC'}</span>
            </button>
            <button
              onClick={() => void toggleMasterRecord()}
              className={`px-2.5 py-1 rounded-lg text-xs font-extrabold flex items-center gap-1 border transition ${
                isRecording
                  ? 'bg-red-600 text-white border-red-400 animate-pulse'
                  : 'bg-slate-800 hover:bg-slate-700 border-slate-700 text-slate-200'
              }`}
            >
              {isRecording ? <Square className="w-3.5 h-3.5" /> : <CircleDot className="w-3.5 h-3.5 text-red-400" />}
              <span>{isRecording ? (isRtlAr ? 'تسجيل...' : 'REC') : (isRtlAr ? 'تسجيل المزيج' : 'MIX REC')}</span>
            </button>
          </div>
        </div>

        {/* Crossfader A <-> B */}
        <div className="bg-slate-950/90 border border-slate-800 rounded-xl px-3 py-2 shrink-0">
          <div className="flex items-center justify-between text-[11px] font-extrabold mb-1.5">
            <span className="text-cyan-400">◄ DECK A</span>
            <button
              onClick={() => setCrossfader(0)}
              className="px-2 py-0.5 rounded bg-slate-800 hover:bg-slate-700 text-slate-200 text-[10px] font-mono"
              title={isRtlAr ? 'توسيط الكروس فيدر' : 'Click to Center Crossfader'}
            >
              {isRtlAr ? 'كروس فيدر' : 'CROSSFADER'} ({crossfader === 0 ? (isRtlAr ? 'وسط' : 'CENTER') : crossfader < 0 ? `A ${Math.round(-crossfader * 100)}%` : `B ${Math.round(crossfader * 100)}%`})
            </button>
            <span className="text-pink-400">DECK B ►</span>
          </div>
          <input
            type="range"
            min={-1}
            max={1}
            step={0.02}
            value={crossfader}
            onChange={(e) => setCrossfader(Number(e.target.value))}
            className="w-full accent-purple-500 h-2.5 cursor-pointer"
          />
        </div>

        {/* Beat FX + 10-Band Master EQ */}
        <div className="bg-slate-950/90 border border-slate-800 rounded-xl p-2.5 shrink-0 flex flex-col gap-2">
          <div className="flex items-center justify-between gap-1 flex-wrap">
            <span className="text-[11px] font-extrabold text-purple-300 flex items-center gap-1">
              <Sparkles className="w-3.5 h-3.5" />
              {isRtlAr ? 'المعادل والمؤثرات' : 'BEAT FX & EQ'}
            </span>
            <div className="flex items-center gap-1">
              {(
                [
                  { id: 'fx_delay', label: isRtlAr ? 'صدى' : 'ECHO' },
                  { id: 'fx_reverb', label: isRtlAr ? 'ريفيرب' : 'REVERB' },
                  { id: 'fx_flanger', label: isRtlAr ? 'فلانجر' : 'FLANGER' },
                  { id: 'fx_filter', label: isRtlAr ? 'فلتر' : 'FILTER' }
                ] as const
              ).map((fx) => (
                <button
                  key={fx.id}
                  onClick={() => {
                    setActiveFx(fx.id);
                    deckAEngine.setEffect(fx.id);
                    deckBEngine.setEffect(fx.id);
                  }}
                  className={`px-2 py-1 rounded-md text-[10px] font-extrabold transition ${
                    activeFx === fx.id
                      ? 'bg-purple-600 text-white shadow-sm'
                      : 'bg-slate-800 text-slate-300 hover:bg-slate-700 hover:text-white'
                  }`}
                >
                  {fx.label}
                </button>
              ))}
            </div>
          </div>

          {/* 10-Band Master EQ Sliders */}
          <div className="grid grid-cols-10 gap-1 items-center">
            {masterEqBands.map((dbVal, idx) => (
              <div key={eqFreqLabels[idx]} className="flex flex-col items-center">
                <input
                  type="range"
                  min={-12}
                  max={12}
                  step={1}
                  value={dbVal}
                  onChange={(e) => {
                    const next = [...masterEqBands];
                    next[idx] = Number(e.target.value);
                    setMasterEqBands(next);
                    mainAudioEngine.applyCustomBands(next);
                  }}
                  className="w-full accent-purple-400 h-1.5 cursor-pointer"
                  title={`${eqFreqLabels[idx]}Hz: ${dbVal > 0 ? `+${dbVal}` : dbVal} dB`}
                />
                <span className="text-[9px] text-slate-300 font-mono mt-1">
                  {eqFreqLabels[idx]}
                </span>
              </div>
            ))}
          </div>

          {/* FX Depth Row */}
          <div className="flex items-center gap-2 pt-1 border-t border-slate-800/80">
            <span className="text-[10px] font-extrabold text-slate-300 shrink-0">
              {isRtlAr ? 'عمق المؤثر' : 'FX DEPTH'}
            </span>
            <input
              type="range"
              min={0}
              max={1}
              step={0.05}
              value={fxWet}
              onChange={(e) => {
                const amt = Number(e.target.value);
                setFxWet(amt);
                deckAEngine.setFxAmount(amt);
                deckBEngine.setFxAmount(amt);
              }}
              className="flex-1 accent-purple-400 h-2 cursor-pointer"
            />
            <span className="text-[11px] font-mono font-bold text-purple-300 w-9 text-right">
              {Math.round(fxWet * 100)}%
            </span>
          </div>
        </div>

        {/* 64 Sampler Pads Matrix (4 Banks x 16 Pads, Spacious & Clear) */}
        <div className="flex-1 min-h-[210px] bg-slate-950/90 border border-slate-800 rounded-xl p-2.5 flex flex-col justify-between gap-2 overflow-hidden">
          <div className="flex items-center justify-between gap-1 shrink-0">
            <span className="text-[11px] font-extrabold text-amber-300 flex items-center gap-1">
              <Zap className="w-3.5 h-3.5" />
              {isRtlAr ? 'لوحة المؤثرات (٦٤ مؤثر)' : '64 SAMPLER PADS'}
            </span>
            <div className="flex items-center gap-1">
              {(['A', 'B', 'C', 'D'] as const).map((bank) => (
                <button
                  key={bank}
                  onClick={() => setActivePadBank(bank)}
                  className={`px-2.5 py-1 rounded-md text-[10px] font-extrabold transition ${
                    activePadBank === bank
                      ? 'bg-amber-500 text-slate-950 shadow-sm'
                      : 'bg-slate-800 text-slate-300 hover:bg-slate-700'
                  }`}
                >
                  {isRtlAr ? `بنك ${bank}` : `BANK ${bank}`}
                </button>
              ))}
            </div>
          </div>

          <div className="flex-1 min-h-[165px] grid grid-cols-4 grid-rows-4 gap-1.5">
            {visiblePads.map((pad, idx) => {
              const isTriggered = activePadId === pad.id;
              return (
                <button
                  key={pad.id}
                  onClick={() => triggerPad(pad)}
                  className={`min-h-[38px] rounded-xl border text-[11px] font-bold px-1.5 py-1 flex flex-col items-center justify-center transition ${
                    isTriggered
                      ? 'bg-amber-400 text-slate-950 border-white scale-95 shadow-lg'
                      : 'bg-slate-900 hover:bg-slate-800 text-slate-100 border-amber-500/35 hover:border-amber-400/70'
                  }`}
                  title={pad.name}
                >
                  <span className={`text-[9px] font-mono font-extrabold leading-none mb-0.5 ${isTriggered ? 'text-slate-950' : 'text-amber-400'}`}>
                    #{isRtlAr ? toArabicDigits(idx + 1) : idx + 1}
                  </span>
                  <span className="truncate w-full text-center leading-tight text-[10px] font-extrabold">
                    {pad.name}
                  </span>
                </button>
              );
            })}
          </div>
        </div>
      </div>

      {/* ==================== DECK B (RIGHT 4 COLS) ==================== */}
      <div
        data-testid="dj-deck-b-panel"
        className="lg:col-span-4 h-full min-h-[500px] lg:min-h-0 bg-slate-900/95 border border-pink-500/35 rounded-2xl p-3 flex flex-col justify-between gap-2.5 overflow-y-auto overflow-x-hidden shadow-xl"
      >
        {/* Deck B Header & Track Loader */}
        <div className="flex items-center justify-between gap-2 bg-slate-950/90 border border-slate-800 rounded-xl px-3 py-2 shrink-0">
          <div className="flex items-center gap-2.5 min-w-0">
            <span className="px-2.5 py-1 rounded-lg bg-pink-500/20 border border-pink-400/50 text-pink-300 font-black text-xs whitespace-nowrap shrink-0">
              DECK B
            </span>
            <div className="min-w-0">
              <div className="text-xs font-extrabold text-white truncate">
                {songB ? songB.title : isRtlAr ? 'اختر مقطعاً لـ Deck B' : 'Load Track to Deck B'}
              </div>
              <div className="text-[11px] text-pink-300/90 font-mono truncate">
                {ytMetaB ? (isRtlAr ? 'مشغل YouTube الرسمي' : 'Official YouTube player') : (formatMs(posBMs) + ' / ' + formatMs(durBMs) + ' • ' + ((deckBEngine.currentBpm || 128) * speedB).toFixed(1) + ' BPM')}
              </div>
            </div>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <button
              onClick={() => setPickerDeck(pickerDeck === 'B' ? null : 'B')}
              className="px-2.5 py-1.5 rounded-lg bg-pink-600/25 hover:bg-pink-600/40 border border-pink-500/50 text-pink-200 text-xs font-bold transition"
            >
              {isRtlAr ? 'المكتبة' : 'Library'}
            </button>
            <button
              onClick={() => fileInputBRef.current?.click()}
              className="p-2 rounded-lg bg-slate-800 hover:bg-slate-700 border border-slate-700 text-pink-300 transition"
              title={isRtlAr ? 'فتح ملف صوتي' : 'Open Audio File'}
            >
              <FolderOpen className="w-4 h-4" />
            </button>
          </div>
        </div>

        <div className="shrink-0 rounded-xl border border-pink-500/30 bg-slate-950/90 p-2">
          <YouTubeDeckEmbed deck="B" videoId={ytVideoIdB} playRequest={0}
            onReady={(player) => {
              ytPlayerBRef.current = player;
              setYtPlayerReadyB(true);
              const gain = crossfader >= 0 ? 1 : Math.max(0, 1 + crossfader);
              player.setVolume(Math.round(volB * gain * 100));
            }}
            onStateChange={(state) => handleYouTubePlayerState('B', state)}
            onError={(code, message) => setYtSearchError(message
              ? (isRtlAr ? ('تعذر تهيئة مشغل Deck B: ' + message) : ('Deck B initialization failed: ' + message))
              : (isRtlAr ? ('تعذر تشغيل فيديو Deck B (رمز ' + code + ').') : ('Deck B YouTube player error (' + code + ').')))} />
          {ytMetaB ? <div className="mt-1 truncate text-[10px] font-bold text-pink-200">{ytMetaB.title} · {ytMetaB.authorName}</div> : <div className="mt-1 text-[10px] text-slate-500">{isRtlAr ? 'اختر نتيجة من البحث لتحميل Deck B.' : 'Choose a search result above to load Deck B.'}</div>}
        </div>
        {/* Deck B Jog Wheel + Pitch/Tempo Fader */}
        <div className="flex items-center justify-around gap-3 py-1 flex-1 min-h-[140px]">
          <div
            onClick={() => togglePlayDeck('B')}
            className={`relative w-32 h-32 xl:w-36 xl:h-36 rounded-full border-4 cursor-pointer flex items-center justify-center transition-transform shrink-0 ${
              playingB
                ? 'border-pink-400 shadow-[0_0_28px_rgba(244,114,182,0.45)] animate-spin'
                : 'border-slate-700 hover:border-pink-500/60'
            }`}
            style={{ animationDuration: `${Math.max(1.2, 3.2 / speedB)}s` }}
            title={playingB ? 'Click to Pause Deck B' : 'Click to Play Deck B'}
          >
            <div className="w-24 h-24 xl:w-28 xl:h-28 rounded-full bg-gradient-to-br from-slate-900 via-slate-950 to-pink-950 border border-slate-700 flex items-center justify-center">
              <div className="w-10 h-10 rounded-full bg-pink-500/20 border border-pink-400 flex items-center justify-center">
                <Disc className="w-5 h-5 text-pink-300" />
              </div>
            </div>
          </div>

          {/* Pitch / Tempo Fader Card */}
          <div className="flex flex-col items-center justify-center gap-1.5 bg-slate-950/85 border border-slate-800 rounded-xl px-3 py-2.5 min-w-[115px]">
            <div className="flex items-center justify-between w-full">
              <span className="text-[10px] text-slate-300 font-extrabold tracking-wider">
                {isRtlAr ? 'السرعة' : 'TEMPO'}
              </span>
              <button
                disabled={Boolean(ytVideoIdB)}
                onClick={() => {
                  setSpeedB(1);
                  deckBEngine.setPitch(1);
                }}
                className="text-[9px] px-1.5 py-0.5 rounded bg-slate-800 hover:bg-slate-700 text-pink-300 font-mono"
                title={isRtlAr ? 'إعادة السرعة إلى 100%' : 'Reset Tempo to 100%'}
              >
                100%
              </button>
            </div>
            <input
              type="range"
              min={0.5}
              max={1.5}
              step={0.01}
              value={speedB}
              disabled={Boolean(ytVideoIdB)}
              onChange={(e) => {
                const v = Number(e.target.value);
                setSpeedB(v);
                deckBEngine.setPitch(v);
              }}
              className="w-24 accent-pink-400 h-2 cursor-pointer"
            />
            <span className="text-xs font-mono font-bold text-pink-300">
              {(speedB * 100).toFixed(0)}%
            </span>
          </div>
        </div>

        {/* Deck B Seekbar with Time Readouts */}
        <div className="flex items-center gap-2 bg-slate-950/90 border border-slate-800/80 rounded-xl px-3 py-1.5 shrink-0">
          <span className="text-[10px] font-mono text-pink-300 w-9">{formatMs(posBMs)}</span>
          <input
            type="range"
            min={0}
            max={durBMs > 0 ? durBMs : 100000}
            step={250}
            value={posBMs}
            onChange={(e) => {
              const t = Number(e.target.value);
              setPosBMs(t);
              deckBEngine.seekTo(t);
            }}
            className="flex-1 accent-pink-400 h-2 cursor-pointer"
          />
          <span className="text-[10px] font-mono text-slate-400 w-9 text-right">{formatMs(durBMs)}</span>
        </div>

        {/* Deck B Transport & Hot Cues */}
        <div className="grid grid-cols-5 gap-1.5 shrink-0">
          <button
            onClick={() => togglePlayDeck('B')}
            className={`py-2 rounded-xl font-extrabold text-xs flex items-center justify-center gap-1 transition ${
              playingB
                ? 'bg-pink-400 text-slate-950 shadow-md'
                : 'bg-pink-500/25 border border-pink-400/50 text-pink-200 hover:bg-pink-500/40'
            }`}
          >
            {playingB ? <Pause className="w-3.5 h-3.5 fill-current" /> : <Play className="w-3.5 h-3.5 fill-current" />}
            <span>{playingB ? (isRtlAr ? 'إيقاف' : 'PAUSE') : (isRtlAr ? 'تشغيل' : 'PLAY')}</span>
          </button>

          <button
            onClick={() => {
              if (deckBEngine.cuePositionMs === 0) {
                deckBEngine.setCue();
              } else {
                deckBEngine.cue();
              }
            }}
            className="py-2 rounded-xl bg-amber-500/20 hover:bg-amber-500/35 border border-amber-500/50 text-amber-300 text-xs font-extrabold transition"
          >
            {isRtlAr ? 'كيو CUE' : 'CUE'}
          </button>

          <button
            onClick={() => {
              if (!deckBEngine.syncTo(deckAEngine).success) {
                setSpeedB(speedA);
                deckBEngine.setPitch(speedA);
              }
            }}
            className="py-2 rounded-xl bg-blue-500/20 hover:bg-blue-500/35 border border-blue-500/50 text-blue-300 text-xs font-extrabold transition"
          >
            {isRtlAr ? 'مزامنة' : 'SYNC'}
          </button>

          <button
            onClick={() => {
              const nextBeats = loopB ? 0 : 4;
              deckBEngine.setLoopBeats(nextBeats);
              setLoopB(nextBeats > 0);
            }}
            className={`py-2 rounded-xl text-xs font-extrabold border transition ${
              loopB
                ? 'bg-emerald-400 text-slate-950 border-emerald-300'
                : 'bg-slate-800 hover:bg-slate-700 text-slate-200 border-slate-700'
            }`}
          >
            {isRtlAr ? 'تكرار' : 'LOOP'}
          </button>

          <button
            onClick={() => {
              deckBEngine.seekTo(0);
              setPosBMs(0);
            }}
            className="py-2 rounded-xl bg-slate-800 hover:bg-slate-700 border border-slate-700 text-slate-200 flex items-center justify-center transition"
            title={isRtlAr ? 'إعادة للبداية' : 'Restart Track'}
          >
            <RotateCcw className="w-4 h-4" />
          </button>
        </div>

        {/* Deck B 3-Band EQ + Channel Volume */}
        <div className="grid grid-cols-4 gap-2 bg-slate-950/90 border border-slate-800 rounded-xl p-2.5 shrink-0">
          {[
            { label: isRtlAr ? 'باص' : 'BASS', val: bassB, set: (v: number) => setBassB(v), unit: 'dB' },
            { label: isRtlAr ? 'ميد' : 'MID', val: midB, set: (v: number) => setMidB(v), unit: 'dB' },
            { label: isRtlAr ? 'تريبل' : 'HIGH', val: highB, set: (v: number) => setHighB(v), unit: 'dB' },
            { label: isRtlAr ? 'الصوت' : 'GAIN', val: Math.round(volB * 100), set: (v: number) => setVolB(v / 100), min: 0, max: 100, unit: '%' }
          ].map((ctrl) => (
            <div key={ctrl.label} className="flex flex-col items-center gap-1">
              <div className="flex items-center justify-between w-full px-0.5">
                <span className="text-[10px] font-extrabold text-slate-300">{ctrl.label}</span>
                <span className="text-[10px] font-mono font-bold text-pink-300">
                  {ctrl.val > 0 && ctrl.unit === 'dB' ? `+${ctrl.val}` : ctrl.val}
                </span>
              </div>
              <input
                type="range"
                min={ctrl.min ?? -12}
                max={ctrl.max ?? 12}
                step={1}
                value={ctrl.val}
                onDoubleClick={() => ctrl.set(ctrl.unit === '%' ? 100 : 0)}
                onChange={(e) => ctrl.set(Number(e.target.value))}
                className="w-full accent-pink-400 h-2 cursor-pointer"
              />
            </div>
          ))}
        </div>
      </div>

      {/* Modal Track Picker Overlay (Only shown when user clicks Library on Deck A or Deck B) */}
      {pickerDeck && (
        <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-6">
          <div className="bg-slate-900 border border-slate-700 rounded-2xl w-full max-w-lg max-h-[75vh] flex flex-col overflow-hidden">
            <div className="flex items-center justify-between px-4 py-3 border-b border-slate-800">
              <h3 className="text-sm font-bold text-white">
                {isRtlAr
                  ? `اختر مقطعاً لتحميله في Deck ${pickerDeck}`
                  : `Select Track for Deck ${pickerDeck}`}
              </h3>
              <button
                onClick={() => setPickerDeck(null)}
                className="px-2.5 py-1 rounded-lg bg-slate-800 text-xs text-slate-300 hover:text-white"
              >
                {isRtlAr ? 'إغلاق' : 'Close'}
              </button>
            </div>
            <div className="flex-1 overflow-y-auto p-3 space-y-1.5">
              {tracks.length === 0 ? (
                <p className="text-xs text-slate-400 text-center py-8">
                  {isRtlAr
                    ? 'المكتبة فارغة حالياً. استخدم زر الملف الصوتي لاختيار أغنية من جهازك.'
                    : 'Your library is empty. Use the folder icon to pick an audio file from your device.'}
                </p>
              ) : (
                tracks.map((track) => (
                  <button
                    key={track.id}
                    onClick={() => loadToDeck(pickerDeck, track)}
                    className="w-full text-left px-3 py-2 rounded-xl bg-slate-950/80 hover:bg-slate-800 flex items-center justify-between"
                  >
                    <div className="min-w-0">
                      <div className="text-xs font-bold text-white truncate">{track.title}</div>
                      <div className="text-[10px] text-slate-400 truncate">{track.artist}</div>
                    </div>
                    <span className="px-2 py-0.5 rounded bg-blue-600/20 text-blue-300 text-[10px] font-bold">
                      LOAD {pickerDeck}
                    </span>
                  </button>
                ))
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
