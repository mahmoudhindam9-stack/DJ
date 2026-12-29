import React, { FormEvent, useEffect, useRef, useState } from 'react';

type DeckId = 'A' | 'B';
type AutomationMode = 'manual' | 'deck-a' | 'deck-b' | 'dual' | 'alternate' | 'random';

interface YouTubeVideo {
  id: string;
  title: string;
  channel: string;
  thumbnail: string;
  duration?: string;
  publishedAt?: string;
}

interface Props {
  isArabic: boolean;
  crossfader: number;
  volumeA: number;
  volumeB: number;
}

interface AutomationState {
  active: boolean;
  mode: AutomationMode;
  queue: YouTubeVideo[];
  cursor: number;
  lastRandomIndex: number;
}

let youtubeIframeApiPromise: Promise<any> | null = null;

function loadYouTubeIframeApi(): Promise<any> {
  if (typeof window === 'undefined') return Promise.reject(new Error('YouTube player is available in the browser only.'));
  const browserWindow = window as any;
  if (browserWindow.YT?.Player) return Promise.resolve(browserWindow.YT);
  if (youtubeIframeApiPromise) return youtubeIframeApiPromise;

  youtubeIframeApiPromise = new Promise((resolve, reject) => {
    const previousReady = browserWindow.onYouTubeIframeAPIReady;
    const timeout = window.setTimeout(() => {
      youtubeIframeApiPromise = null;
      reject(new Error('YouTube player API did not load. Check the network connection and try again.'));
    }, 15000);

    browserWindow.onYouTubeIframeAPIReady = () => {
      if (typeof previousReady === 'function') previousReady();
      window.clearTimeout(timeout);
      resolve(browserWindow.YT);
    };

    let script = document.querySelector<HTMLScriptElement>('script[data-youtube-iframe-api="true"]');
    if (!script) {
      script = document.createElement('script');
      script.src = 'https://www.youtube.com/iframe_api';
      script.async = true;
      script.dataset.youtubeIframeApi = 'true';
      script.onerror = () => {
        window.clearTimeout(timeout);
        youtubeIframeApiPromise = null;
        reject(new Error('Could not load the official YouTube player script.'));
      };
      document.head.appendChild(script);
    }
  }).catch((error) => {
    youtubeIframeApiPromise = null;
    throw error;
  });

  return youtubeIframeApiPromise;
}

function extractYouTubeVideoId(input: string): string | null {
  const value = input.trim();
  if (/^[A-Za-z0-9_-]{11}$/.test(value)) return value;

  try {
    const url = new URL(value);
    const host = url.hostname.toLowerCase().replace(/^www\./, '');
    if (host === 'youtu.be') {
      const id = url.pathname.split('/').filter(Boolean)[0] || '';
      return /^[A-Za-z0-9_-]{11}$/.test(id) ? id : null;
    }
    if (!['youtube.com', 'm.youtube.com', 'music.youtube.com'].includes(host)) return null;
    let id = url.searchParams.get('v') || '';
    if (!id) {
      const segments = url.pathname.split('/').filter(Boolean);
      if (['shorts', 'embed', 'live', 'v'].includes(segments[0])) id = segments[1] || '';
    }
    return /^[A-Za-z0-9_-]{11}$/.test(id) ? id : null;
  } catch {
    return null;
  }
}

function toYouTubeVideo(item: any): YouTubeVideo | null {
  const id = String(item?.id || item?.videoId || '').trim();
  if (!/^[A-Za-z0-9_-]{11}$/.test(id)) return null;
  return {
    id,
    title: String(item?.title || 'YouTube video'),
    channel: String(item?.channel || item?.authorName || 'YouTube'),
    thumbnail: String(item?.thumbnail || item?.thumbnailUrl || ''),
    duration: item?.duration ? String(item.duration) : undefined,
    publishedAt: item?.publishedAt ? String(item.publishedAt) : undefined,
  };
}

export const YouTubeDJControls: React.FC<Props> = ({ isArabic, crossfader, volumeA, volumeB }) => {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<YouTubeVideo[]>([]);
  const [queue, setQueue] = useState<YouTubeVideo[]>([]);
  const [mode, setMode] = useState<AutomationMode>('manual');
  const [searching, setSearching] = useState(false);
  const [playersReady, setPlayersReady] = useState({ A: false, B: false });
  const [playing, setPlaying] = useState({ A: false, B: false });
  const [currentA, setCurrentA] = useState<YouTubeVideo | null>(null);
  const [currentB, setCurrentB] = useState<YouTubeVideo | null>(null);
  const [automationActive, setAutomationActive] = useState(false);
  const [message, setMessage] = useState('');
  const [messageIsError, setMessageIsError] = useState(false);

  const playerHostARef = useRef<HTMLDivElement | null>(null);
  const playerHostBRef = useRef<HTMLDivElement | null>(null);
  const playerARef = useRef<any>(null);
  const playerBRef = useRef<any>(null);
  const automationRef = useRef<AutomationState>({
    active: false,
    mode: 'manual',
    queue: [],
    cursor: 0,
    lastRandomIndex: -1,
  });
  const advanceAutomationRef = useRef<(endedDeck: DeckId) => void>(() => undefined);

  const showMessage = (text: string, isError = false) => {
    setMessage(text);
    setMessageIsError(isError);
  };

  const setCurrentDeckVideo = (deck: DeckId, video: YouTubeVideo) => {
    if (deck === 'A') setCurrentA(video);
    else setCurrentB(video);
  };

  const getPlayer = (deck: DeckId) => (deck === 'A' ? playerARef.current : playerBRef.current);

  useEffect(() => {
    let cancelled = false;

    const createPlayers = async () => {
      try {
        const YT = await loadYouTubeIframeApi();
        if (cancelled || !playerHostARef.current || !playerHostBRef.current) return;

        const makePlayer = (deck: DeckId, host: HTMLDivElement) => new YT.Player(host, {
          width: '100%',
          height: '208',
          playerVars: {
            autoplay: 0,
            controls: 1,
            enablejsapi: 1,
            playsinline: 1,
            rel: 0,
            origin: window.location.origin,
          },
          events: {
            onReady: (event: any) => {
              if (cancelled) return;
              if (deck === 'A') {
                playerARef.current = event.target;
                setPlayersReady((state) => ({ ...state, A: true }));
              } else {
                playerBRef.current = event.target;
                setPlayersReady((state) => ({ ...state, B: true }));
              }
              event.target.setVolume(100);
            },
            onStateChange: (event: any) => {
              if (cancelled) return;
              const state = event.data;
              if (state === 1) setPlaying((current) => ({ ...current, [deck]: true }));
              if (state === 0 || state === 2 || state === 5) setPlaying((current) => ({ ...current, [deck]: false }));
              if (state === 0) advanceAutomationRef.current(deck);
            },
            onError: (event: any) => {
              if (cancelled) return;
              const code = Number(event?.data);
              const text = code === 101 || code === 150
                ? (isArabic ? 'هذا الفيديو لا يسمح بالتشغيل داخل مشغل خارجي.' : 'This video does not allow playback in an embedded player.')
                : (isArabic ? 'تعذر تشغيل فيديو YouTube.' : 'YouTube could not play this video.');
              showMessage(text, true);
              setPlaying((current) => ({ ...current, [deck]: false }));
            },
          },
        });

        playerARef.current = makePlayer('A', playerHostARef.current);
        playerBRef.current = makePlayer('B', playerHostBRef.current);
      } catch (error) {
        if (!cancelled) showMessage(error instanceof Error ? error.message : 'YouTube player initialization failed.', true);
      }
    };

    void createPlayers();

    return () => {
      cancelled = true;
      try { playerARef.current?.destroy?.(); } catch { /* Player may not have finished initializing. */ }
      try { playerBRef.current?.destroy?.(); } catch { /* Player may not have finished initializing. */ }
      playerARef.current = null;
      playerBRef.current = null;
    };
  }, [isArabic]);

  useEffect(() => {
    const gainA = crossfader <= 0 ? 1 : Math.max(0, 1 - crossfader);
    const gainB = crossfader >= 0 ? 1 : Math.max(0, 1 + crossfader);
    const safeA = Math.max(0, Math.min(100, Math.round((Number(volumeA) || 0) * gainA * 100)));
    const safeB = Math.max(0, Math.min(100, Math.round((Number(volumeB) || 0) * gainB * 100)));
    try { playerARef.current?.setVolume?.(safeA); } catch { /* Player is not ready yet. */ }
    try { playerBRef.current?.setVolume?.(safeB); } catch { /* Player is not ready yet. */ }
  }, [crossfader, volumeA, volumeB, playersReady.A, playersReady.B]);

  const assignToDeck = (deck: DeckId, video: YouTubeVideo) => {
    const player = getPlayer(deck);
    if (!player || !playersReady[deck]) {
      showMessage(isArabic ? 'مشغل YouTube لم يجهز بعد.' : 'The YouTube player is not ready yet.', true);
      return;
    }
    automationRef.current.active = false;
    setAutomationActive(false);
    setCurrentDeckVideo(deck, video);
    showMessage(isArabic ? `تم تحميل "${video.title}" إلى Deck ${deck}. اضغط تشغيل داخل المشغل.` : `Loaded "${video.title}" into Deck ${deck}. Press Play in the visible player.`);
    player.cueVideoById(video.id);
  };

  const addToQueue = (video: YouTubeVideo) => {
    setQueue((current) => current.some((item) => item.id === video.id) ? current : [...current, video]);
    showMessage(isArabic ? 'أُضيف المقطع إلى قائمة Auto DJ.' : 'Added to the Auto DJ queue.');
  };

  const handleSearch = async (event?: FormEvent) => {
    event?.preventDefault();
    const value = query.trim();
    if (!value) return;
    if (value.length > 150 && !extractYouTubeVideoId(value)) {
      showMessage(isArabic ? 'اكتب اسم أغنية أقصر أو الصق رابط فيديو.' : 'Use a shorter song name or paste a video URL.', true);
      return;
    }

    setSearching(true);
    setResults([]);
    showMessage('');
    const controller = new AbortController();
    const timeout = window.setTimeout(() => controller.abort(), 15000);

    try {
      const videoId = extractYouTubeVideoId(value);
      const endpoint = videoId
        ? '/api/youtube/resolve?id=' + encodeURIComponent(videoId)
        : '/api/youtube/search?q=' + encodeURIComponent(value);
      const response = await fetch(endpoint, { headers: { Accept: 'application/json' }, signal: controller.signal });
      const payload = await response.json().catch(() => null);
      if (!response.ok || !payload?.ok) {
        throw new Error(payload?.error || (isArabic ? 'فشل البحث في YouTube.' : 'YouTube search failed.'));
      }

      if (videoId) {
        const video = toYouTubeVideo(payload.item);
        if (!video) throw new Error(isArabic ? 'لم يتم العثور على الفيديو أو أنه لا يقبل التشغيل المضمن.' : 'Video was not found or does not allow embedded playback.');
        setResults([video]);
        showMessage(isArabic ? 'تم العثور على الفيديو. اختر Deck A أو Deck B.' : 'Video found. Choose Deck A or Deck B.');
      } else {
        const items = (Array.isArray(payload.items) ? payload.items : [])
          .map(toYouTubeVideo)
          .filter((item: YouTubeVideo | null): item is YouTubeVideo => Boolean(item));
        setResults(items);
        showMessage(items.length
          ? (isArabic ? `تم العثور على ${items.length} نتيجة من YouTube.` : `Found ${items.length} YouTube results.`)
          : (isArabic ? 'لم يتم العثور على نتائج.' : 'No YouTube results found.'));
      }
    } catch (error) {
      const text = error instanceof Error && error.name === 'AbortError'
        ? (isArabic ? 'انتهت مهلة البحث. حاول مرة أخرى.' : 'The search timed out. Please try again.')
        : (error instanceof Error ? error.message : 'YouTube search failed.');
      showMessage(text, true);
    } finally {
      window.clearTimeout(timeout);
      setSearching(false);
    }
  };

  advanceAutomationRef.current = (endedDeck: DeckId) => {
    const state = automationRef.current;
    if (!state.active || state.mode === 'manual' || state.queue.length === 0) return;
    if ((state.mode === 'deck-a' && endedDeck !== 'A') || (state.mode === 'deck-b' && endedDeck !== 'B')) return;

    let targetDeck: DeckId = endedDeck;
    let index = 0;

    if (state.mode === 'deck-a') targetDeck = 'A';
    else if (state.mode === 'deck-b') targetDeck = 'B';
    else if (state.mode === 'alternate') targetDeck = endedDeck === 'A' ? 'B' : 'A';

    if (state.mode === 'random') {
      if (state.queue.length === 1) index = 0;
      else {
        do { index = Math.floor(Math.random() * state.queue.length); }
        while (index === state.lastRandomIndex);
      }
      state.lastRandomIndex = index;
    } else {
      index = state.cursor % state.queue.length;
      state.cursor += 1;
    }

    const nextVideo = state.queue[index];
    const player = getPlayer(targetDeck);
    if (!nextVideo || !player) {
      state.active = false;
      setAutomationActive(false);
      showMessage(isArabic ? 'توقفت الأتمتة لأن المشغل غير متاح.' : 'Auto DJ stopped because a player is unavailable.', true);
      return;
    }

    setCurrentDeckVideo(targetDeck, nextVideo);
    player.loadVideoById(nextVideo.id);
    showMessage(isArabic ? `Auto DJ: تشغيل "${nextVideo.title}" على Deck ${targetDeck}.` : `Auto DJ: playing "${nextVideo.title}" on Deck ${targetDeck}.`);
  };

  const startAutomation = () => {
    if (mode === 'manual') {
      showMessage(isArabic ? 'اختر نمط Auto DJ أولاً.' : 'Choose an Auto DJ mode first.', true);
      return;
    }
    if (!queue.length) {
      showMessage(isArabic ? 'أضف مقاطع إلى قائمة Auto DJ أولاً.' : 'Add videos to the Auto DJ queue first.', true);
      return;
    }
    if (!playersReady.A || !playersReady.B) {
      showMessage(isArabic ? 'انتظر حتى يجهز مشغلا الديكين.' : 'Wait until both deck players are ready.', true);
      return;
    }

    const state: AutomationState = {
      active: true,
      mode,
      queue: [...queue],
      cursor: 0,
      lastRandomIndex: -1,
    };
    automationRef.current = state;
    setAutomationActive(true);

    const startOnDeck = (deck: DeckId, video: YouTubeVideo) => {
      setCurrentDeckVideo(deck, video);
      getPlayer(deck)?.loadVideoById(video.id);
    };

    if (mode === 'deck-b') {
      startOnDeck('B', state.queue[state.cursor]);
      state.cursor += 1;
    } else if (mode === 'dual') {
      startOnDeck('A', state.queue[state.cursor]);
      state.cursor += 1;
      if (state.queue.length > 1) {
        startOnDeck('B', state.queue[state.cursor]);
        state.cursor += 1;
      }
    } else if (mode === 'random') {
      const index = Math.floor(Math.random() * state.queue.length);
      state.lastRandomIndex = index;
      startOnDeck('A', state.queue[index]);
    } else {
      startOnDeck('A', state.queue[state.cursor]);
      state.cursor += 1;
    }

    showMessage(isArabic ? 'بدأ Auto DJ بعد تأكيدك. يمكنك إيقافه في أي وقت.' : 'Auto DJ started after your confirmation. You can stop it at any time.');
  };

  const stopAutomation = () => {
    automationRef.current.active = false;
    setAutomationActive(false);
    try { playerARef.current?.pauseVideo?.(); } catch { /* Player may be unavailable. */ }
    try { playerBRef.current?.pauseVideo?.(); } catch { /* Player may be unavailable. */ }
    setPlaying({ A: false, B: false });
    showMessage(isArabic ? 'تم إيقاف Auto DJ.' : 'Auto DJ stopped.');
  };

  const togglePause = () => {
    const shouldPause = playing.A || playing.B;
    [playerARef.current, playerBRef.current].forEach((player) => {
      try {
        if (shouldPause) player?.pauseVideo?.();
        else player?.playVideo?.();
      } catch { /* Player may not have a current video. */ }
    });
  };

  const removeFromQueue = (videoId: string) => {
    setQueue((current) => current.filter((item) => item.id !== videoId));
    automationRef.current.active = false;
    setAutomationActive(false);
  };

  const modes: { value: AutomationMode; en: string; ar: string }[] = [
    { value: 'manual', en: 'Manual assignment', ar: 'اختيار يدوي' },
    { value: 'deck-a', en: 'Auto DJ — Deck A', ar: 'Auto DJ — الديك A' },
    { value: 'deck-b', en: 'Auto DJ — Deck B', ar: 'Auto DJ — الديك B' },
    { value: 'dual', en: 'Dual decks — play A + B', ar: 'تشغيل الديكين معاً' },
    { value: 'alternate', en: 'Alternate A / B', ar: 'التبديل بين A و B' },
    { value: 'random', en: 'Random Auto DJ', ar: 'تشغيل عشوائي تلقائي' },
  ];

  const deckPanel = (deck: DeckId, video: YouTubeVideo | null, isReady: boolean, isPlaying: boolean, hostRef: React.RefObject<HTMLDivElement | null>, accent: 'cyan' | 'pink') => (
    <div className={`lg:col-span-4 rounded-xl border ${accent === 'cyan' ? 'border-cyan-500/35' : 'border-pink-500/35'} bg-slate-950/80 p-2.5 min-w-0`}>
      <div className="flex items-center justify-between gap-2 mb-2">
        <div className={`text-xs font-black tracking-wide ${accent === 'cyan' ? 'text-cyan-300' : 'text-pink-300'}`}>
          {isArabic ? `مشغل YouTube — Deck ${deck}` : `YOUTUBE PLAYER — DECK ${deck}`}
        </div>
        <span className={`text-[10px] ${isReady ? 'text-emerald-300' : 'text-amber-300'}`}>
          {isReady ? (isPlaying ? (isArabic ? 'يعمل' : 'PLAYING') : (isArabic ? 'جاهز' : 'READY')) : (isArabic ? 'جارٍ التحميل' : 'LOADING')}
        </span>
      </div>
      <div ref={hostRef} className="w-full min-h-[200px] aspect-video overflow-hidden rounded-lg bg-black" />
      <div className="mt-2 min-w-0">
        <div className="text-[11px] font-bold text-white truncate">{video?.title || (isArabic ? 'لا يوجد فيديو محمّل' : 'No video loaded')}</div>
        <div className="text-[10px] text-slate-400 truncate">{video?.channel || 'YouTube'}</div>
      </div>
    </div>
  );

  return (
    <section data-testid="youtube-dual-deck-automation" className="lg:col-span-12 grid grid-cols-1 lg:grid-cols-12 gap-3 rounded-2xl border border-red-500/25 bg-slate-900/95 p-3 shadow-xl">
      <div className="lg:col-span-4 flex min-w-0 flex-col gap-2">
        <div className="text-xs font-extrabold text-white">{isArabic ? 'بحث YouTube و Auto DJ' : 'YOUTUBE SEARCH & AUTO DJ'}</div>
        <form onSubmit={(event) => void handleSearch(event)} className="flex gap-1.5">
          <input
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder={isArabic ? 'اسم أغنية أو رابط YouTube...' : 'Song name or YouTube URL...'}
            className="min-w-0 flex-1 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-2 text-xs text-white placeholder-slate-500 outline-none focus:border-red-400"
            aria-label={isArabic ? 'ابحث باسم أغنية أو الصق رابط يوتيوب' : 'Search song name or paste a YouTube URL'}
          />
          <button type="submit" disabled={searching || !query.trim()} className="rounded-lg bg-red-600 px-3 py-2 text-[11px] font-bold text-white disabled:opacity-50">
            {searching ? '…' : (isArabic ? 'بحث' : 'Search')}
          </button>
        </form>
        <div className="max-h-[190px] min-h-[70px] space-y-1 overflow-y-auto pr-1">
          {results.length === 0 ? (
            <div className="rounded-lg bg-slate-950/60 p-3 text-[10px] leading-5 text-slate-400">
              {isArabic ? 'اكتب اسم الأغنية للبحث الرسمي، أو الصق رابط فيديو. اختر تحميله إلى A أو B، أو أضفه لقائمة Auto DJ.' : 'Search by song name or paste a video URL. Load a result to Deck A or B, or add it to the Auto DJ queue.'}
            </div>
          ) : results.map((video) => (
            <div key={video.id} className="flex items-center gap-2 rounded-lg border border-slate-800 bg-slate-950/80 p-1.5">
              {video.thumbnail ? <img src={video.thumbnail} alt="" className="h-9 w-14 shrink-0 rounded object-cover" referrerPolicy="no-referrer" /> : null}
              <div className="min-w-0 flex-1">
                <div className="truncate text-[10px] font-bold text-white">{video.title}</div>
                <div className="truncate text-[9px] text-slate-400">{video.channel}</div>
              </div>
              <div className="flex shrink-0 flex-col gap-1">
                <button type="button" onClick={() => assignToDeck('A', video)} className="rounded bg-cyan-700/80 px-1.5 py-1 text-[9px] font-bold text-white">A</button>
                <button type="button" onClick={() => assignToDeck('B', video)} className="rounded bg-pink-700/80 px-1.5 py-1 text-[9px] font-bold text-white">B</button>
                <button type="button" onClick={() => addToQueue(video)} className="rounded bg-slate-700 px-1.5 py-1 text-[9px] font-bold text-white">{isArabic ? '+ قائمة' : '+ Queue'}</button>
              </div>
            </div>
          ))}
        </div>
        <div className="rounded-lg border border-slate-800 bg-slate-950/70 p-2">
          <div className="mb-1 flex items-center justify-between gap-2">
            <span className="text-[10px] font-extrabold text-amber-300">{isArabic ? `قائمة Auto DJ (${queue.length})` : `AUTO DJ QUEUE (${queue.length})`}</span>
            <button type="button" onClick={() => { setQueue([]); automationRef.current.active = false; setAutomationActive(false); }} className="text-[9px] text-slate-400 hover:text-white">{isArabic ? 'مسح' : 'Clear'}</button>
          </div>
          <div className="max-h-[78px] space-y-1 overflow-y-auto">
            {queue.length === 0 ? <div className="text-[9px] text-slate-500">{isArabic ? 'القائمة فارغة.' : 'Queue is empty.'}</div> : queue.map((video, index) => (
              <div key={video.id} className="flex items-center gap-1.5 text-[9px]">
                <span className="w-4 shrink-0 text-slate-500">{index + 1}.</span>
                <span className="min-w-0 flex-1 truncate text-slate-200">{video.title}</span>
                <button type="button" onClick={() => removeFromQueue(video.id)} className="px-1 text-red-300">×</button>
              </div>
            ))}
          </div>
        </div>
        <select value={mode} onChange={(event) => setMode(event.target.value as AutomationMode)} className="w-full rounded-lg border border-slate-700 bg-slate-950 px-2 py-2 text-[10px] text-white" aria-label={isArabic ? 'نمط أتمتة الدي جي' : 'DJ automation mode'}>
          {modes.map((item) => <option key={item.value} value={item.value}>{isArabic ? item.ar : item.en}</option>)}
        </select>
        <div className="flex flex-wrap gap-1.5">
          <button type="button" onClick={startAutomation} disabled={mode === 'manual' || !queue.length || !playersReady.A || !playersReady.B} className="flex-1 rounded-lg bg-emerald-600 px-2 py-2 text-[10px] font-extrabold text-white disabled:opacity-40">{isArabic ? 'ابدأ Auto DJ' : 'START AUTO DJ'}</button>
          <button type="button" onClick={togglePause} disabled={!playersReady.A || !playersReady.B} className="rounded-lg bg-slate-700 px-2 py-2 text-[10px] font-bold text-white disabled:opacity-40">{playing.A || playing.B ? (isArabic ? 'إيقاف مؤقت' : 'PAUSE') : (isArabic ? 'استئناف' : 'RESUME')}</button>
          <button type="button" onClick={stopAutomation} disabled={!automationActive && !playing.A && !playing.B} className="rounded-lg bg-red-950 px-2 py-2 text-[10px] font-bold text-red-200 disabled:opacity-40">{isArabic ? 'إيقاف' : 'STOP'}</button>
        </div>
        {message ? <div role="status" className={`text-[10px] leading-4 ${messageIsError ? 'text-amber-300' : 'text-emerald-300'}`}>{message}</div> : null}
        <div className="text-[9px] leading-4 text-slate-500">{isArabic ? 'التشغيل يتم داخل مشغلات YouTube الرسمية الظاهرة. لا يتم استخراج أو تنزيل صوت الفيديو.' : 'Playback uses visible official YouTube players. Video audio is not extracted or downloaded.'}</div>
      </div>
      {deckPanel('A', currentA, playersReady.A, playing.A, playerHostARef, 'cyan')}
      {deckPanel('B', currentB, playersReady.B, playing.B, playerHostBRef, 'pink')}
    </section>
  );
};
