// RPC bridge, TMDB catalog/details/search, cloud account/profile sync,
// Firestore mirrors, screen lease lifecycle, and Watch Together / TV handoff.
const pendingRpc = new Map()
let rpcSeq = 0, accountInfo = null, leaseTimer = null, leaseActive = false
let searchTimer = null, searchSeq = 0, isSearching = false, selectedGenre = null, searchGenreIndex = 0
let tmdbResults = [], detailsCache = new Map(), seasonCache = new Map()
let partyState = null, partyPoll = null, tvDevices = []

const searchGenres = [
  { id: 28, name: 'Action' },
  { id: 12, name: 'Adventure' },
  { id: 16, name: 'Animation' },
  { id: 35, name: 'Comedy' },
  { id: 99, name: 'Documentary' },
  { id: 18, name: 'Drama' },
  { id: 10751, name: 'Family' },
  { id: 14, name: 'Fantasy' },
  { id: 27, name: 'Horror' },
  { id: 10749, name: 'Romance' },
  { id: 878, name: 'Science Fiction' },
  { id: 53, name: 'Thriller' }
]

function rpc(op, args = {}) {
  return new Promise((resolve, reject) => {
    const id = String(++rpcSeq)
    const timer = setTimeout(() => {
      pendingRpc.delete(id)
      reject(new Error('Request timed out.'))
    }, 25000)
    pendingRpc.set(id, { resolve, reject, timer })
    send('rpc:' + JSON.stringify({ id, op, owner, args }))
  })
}

function handleRpcReply(data) {
  const entry = pendingRpc.get(data.id)
  if (!entry) return
  pendingRpc.delete(data.id)
  clearTimeout(entry.timer)
  if (data.error) entry.reject(new Error(data.error))
  else entry.resolve(data.result)
}

function mapTmdbItem(x, forcedType = '') {
  const type = forcedType || (x.media_type === 'tv' || (!x.media_type && x.first_air_date) ? 'tv' : 'movie')
  if (!x.backdrop_path && !x.poster_path) return null
  const poster = x.poster_path || x.backdrop_path
  const backdrop = x.backdrop_path || x.poster_path
  if (![poster, backdrop].every(p => /^\/[\w.-]+$/.test(p))) return null
  const releaseDate = String(x.release_date || x.first_air_date || '')
  const year = releaseDate.slice(0, 4)
  return {
    id: type + x.id,
    tm: x.id,
    title: x.title || x.name || 'Untitled',
    poster,
    backdrop,
    type,
    year,
    releaseDate,
    overview: x.overview || '',
    genre: (x.genre_ids || []).map(id => searchGenres.find(g => g.id === id)?.name).find(Boolean) || '',
    remote: true
  }
}

let logoCache = {}, logoInFlight = new Set()
try { logoCache = JSON.parse(localStorage.getItem('logoCache') || '{}') || {} } catch (_) { logoCache = {} }
function logoKey(x) {
  const num = mediaNumericId(x)
  return num ? ((x.type === 'tv' ? 'tv' : 'movie') + ':' + num) : ''
}
function getLogoUrl(x) {
  const k = logoKey(x)
  if (!k) return ''
  const v = logoCache[k]
  return typeof v === 'string' && v.startsWith('https://image.tmdb.org/') ? v : ''
}
function logoMarkup(x) {
  const u = getLogoUrl(x)
  if (u) return '<img class="titleLogo" src="' + esc(u) + '" alt="' + esc(x.title) + '">'
  ensureLogo(x)
  return word(x)
}
async function ensureLogo(x) {
  if (!x || x.url) return
  const k = logoKey(x)
  if (!k || k in logoCache || logoInFlight.has(k)) return
  logoInFlight.add(k)
  try {
    const path = (x.type === 'tv' ? 'tv' : 'movie') + '/' + mediaNumericId(x) + '/images'
    const data = await rpc('catalog', { path })
    const logos = data.logos || []
    const pick = logos.find(l => l.iso_639_1 === 'en' && /^\/[\w.-]+\.(png|webp)$/i.test(l.file_path || ''))
      || logos.find(l => l.iso_639_1 === 'en' && /^\/[\w.-]+$/i.test(l.file_path || ''))
      || logos.find(l => /^\/[\w.-]+$/i.test(l.file_path || ''))
    logoCache[k] = pick ? ('https://image.tmdb.org/t/p/w500' + pick.file_path) : ''
    save('logoCache', logoCache)
    if (logoCache[k]) {
      // Swap matching logo slots live without disrupting focus or animations.
      document.querySelectorAll('[data-logo-key="' + k + '"]').forEach(node => {
        node.innerHTML = '<img class="titleLogo" src="' + esc(logoCache[k]) + '" alt="' + esc(x.title) + '">'
      })
    }
  } catch (_) {
    logoCache[k] = ''
  } finally {
    logoInFlight.delete(k)
  }
}

async function restoreSessionOnBoot() {
  if (window.__testMode) { go('Home', false); return }
  try {
    const res = await rpc('restore')
    if (res && res.uid) {
      owner = 'user:' + res.uid
      loadProfiles()
      profileIndex = 0
      stack = []
      await syncAccountAfterLogin()
      go(profiles.length > 1 ? 'Profiles' : 'Home', false)
      return
    }
  } catch (_) {}
  owner = 'guest'
  loadProfiles()
  go('Auth', false)
}

async function loadCatalog() {
  try {
    const data = await rpc('catalog', { path: 'trending/all/week' })
    const mapped = (data.results || [])
      .filter(x => ['tv', 'movie'].includes(x.media_type) && !movies.includes(x.id))
      .map(mapTmdbItem)
      .filter(Boolean)
    if (mapped.length) {
      extra = mapped
      save('extra', extra)
      if (page === 'Home' && !playing) render()
    }
  } catch (e) {
    // Keep bundled catalog silently when offline or TMDB key is missing.
  }
}

function notifySearchUpdated() {
  if (page === 'Search' && typeof window.updateSearchResults === 'function') window.updateSearchResults()
  else if (page === 'Search') render()
}

function kidSafe(item) {
  if (!profile || !profile.kid) return true
  if (item.kid) return true
  const g = String(item.genre || '')
  return ['Animation', 'Family', 'Adventure', 'Comedy', 'Fantasy', 'Documentary'].includes(g)
}

function queueLiveSearch(q) {
  clearTimeout(searchTimer)
  const seq = ++searchSeq
  selectedGenre = null
  const trimmed = String(q || '').trim()
  if (!trimmed) {
    tmdbResults = []
    isSearching = false
    notifySearchUpdated()
    return
  }
  // Keep instant local matches responsive while live TMDB search runs.
  isSearching = true
  notifySearchUpdated()
  searchTimer = setTimeout(async () => {
    try {
      const data = await rpc('catalog', { path: 'search/multi', query: trimmed })
      if (seq !== searchSeq) return
      const hits = (data.results || [])
        .filter(x => ['tv', 'movie'].includes(x.media_type))
        .map(x => mapTmdbItem(x))
        .filter(Boolean)
        .filter(kidSafe)
      // Fallback to local matches only when offline or TMDB returned nothing.
      const local = all().filter(x => [x.title, x.genre, x.year].join(' ').toLowerCase().includes(trimmed.toLowerCase()))
      const seen = new Set(hits.map(x => x.id))
      tmdbResults = [...hits, ...local.filter(x => !seen.has(x.id))].slice(0, 20)
    } catch (_) {
      if (seq !== searchSeq) return
      tmdbResults = all().filter(x => [x.title, x.genre, x.year].join(' ').toLowerCase().includes(trimmed.toLowerCase())).slice(0, 20)
    }
    if (seq !== searchSeq) return
    isSearching = false
    focusId = 0
    notifySearchUpdated()
  }, 420)
}

async function selectSearchGenre(genreObj) {
  if (!genreObj) return
  clearTimeout(searchTimer)
  const seq = ++searchSeq
  selectedGenre = genreObj
  query = ''
  isSearching = true
  tmdbResults = []
  focusId = 0
  const inp = $('.searchField')
  if (inp) inp.value = ''
  notifySearchUpdated()
  try {
    const [mData, tData] = await Promise.all([
      rpc('catalog', { path: 'discover/movie', genre: String(genreObj.id) }).catch(() => ({ results: [] })),
      rpc('catalog', { path: 'discover/tv', genre: String(genreObj.id) }).catch(() => ({ results: [] }))
    ])
    if (seq !== searchSeq) return
    const moviesList = (mData.results || []).slice(0, 12).map(x => mapTmdbItem(x, 'movie')).filter(Boolean)
    const tvList = (tData.results || []).slice(0, 10).map(x => mapTmdbItem(x, 'tv')).filter(Boolean)
    const merged = []
    for (let i = 0; i < Math.max(moviesList.length, tvList.length); i++) {
      if (moviesList[i]) merged.push(moviesList[i])
      if (tvList[i]) merged.push(tvList[i])
    }
    const local = all().filter(x => String(x.genre || '').toLowerCase() === genreObj.name.toLowerCase())
    const seen = new Set(merged.map(x => x.id))
    tmdbResults = [...merged, ...local.filter(x => !seen.has(x.id))].filter(kidSafe).slice(0, 20)
  } catch (_) {
    if (seq !== searchSeq) return
    tmdbResults = all().filter(x => String(x.genre || '').toLowerCase() === genreObj.name.toLowerCase()).filter(kidSafe).slice(0, 20)
  }
  if (seq !== searchSeq) return
  isSearching = false
  focusId = 0
  notifySearchUpdated()
}

async function ensureDetails(x) {
  if (!x || x.url || !x.tm) return null
  const key = (x.type === 'tv' ? 'tv' : 'movie') + ':' + x.tm
  if (detailsCache.has(key)) return detailsCache.get(key)
  try {
    const d = await rpc('catalog', { path: (x.type === 'tv' ? 'tv' : 'movie') + '/' + x.tm })
    const castList = (d.credits?.cast || []).slice(0, 12).map(c => ({
      name: c.name || '',
      character: c.character || '',
      profile: c.profile_path && /^\/[\w.-]+$/.test(c.profile_path) ? c.profile_path : ''
    })).filter(c => c.name)
    const creator = x.type === 'tv'
      ? (d.created_by || []).map(c => c.name).filter(Boolean).slice(0, 3).join(', ')
      : (d.credits?.crew || []).filter(c => c.job === 'Director').map(c => c.name).filter(Boolean).slice(0, 2).join(', ')
    const releaseDate = String(d.release_date || d.first_air_date || x.releaseDate || '')
    const today = new Date().toISOString().slice(0, 10)
    let hasDigital = false, hasTheater = false
    if (x.type === 'movie' && d.release_dates?.results) {
      for (const c of d.release_dates.results) {
        for (const rd of (c.release_dates || [])) {
          const dt = String(rd.release_date || '').slice(0, 10)
          if (dt && dt <= today) {
            if (rd.type === 4 || rd.type === 5 || rd.type === 6) hasDigital = true
            if (rd.type === 2 || rd.type === 3) hasTheater = true
          }
        }
      }
    }
    const theatricalOnly = x.type === 'movie' && hasTheater && !hasDigital
    const info = {
      overview: d.overview || x.overview || '',
      cast: castList.slice(0, 8).map(c => c.name).join(' · '),
      castList,
      creator,
      genres: (d.genres || []).map(g => g.name).filter(Boolean),
      runtime: d.runtime ? Math.floor(d.runtime / 60) + 'h ' + (d.runtime % 60) + 'm' : (d.episode_run_time?.[0] ? d.episode_run_time[0] + 'm' : ''),
      score: d.vote_average ? d.vote_average.toFixed(1) : '',
      seasons: (d.seasons || []).filter(s => s.season_number >= 1).map(s => ({ number: s.season_number, name: s.name, count: s.episode_count })),
      recommendations: (d.recommendations?.results || []).slice(0, 12).map(x => mapTmdbItem(x)).filter(Boolean),
      year: releaseDate.slice(0, 4) || x.year || '',
      releaseDate,
      theatricalOnly
    }
    detailsCache.set(key, info)
    if (page === 'Details' && item && item.id === x.id) render()
    return info
  } catch (_) {
    return null
  }
}

async function ensureSeason(x, season) {
  if (!x || x.type !== 'tv' || !x.tm) return []
  const key = x.tm + ':' + season
  if (seasonCache.has(key)) return seasonCache.get(key)
  try {
    const data = await rpc('catalog', { path: 'tv/' + x.tm + '/season/' + season })
    const eps = (data.episodes || []).map(ep => ({
      number: ep.episode_number,
      season,
      name: ep.name || ('Episode ' + ep.episode_number),
      overview: ep.overview || '',
      runtime: ep.runtime ? ep.runtime + 'm' : '',
      still: ep.still_path && /^\/[\w.-]+$/.test(ep.still_path) ? ('https://image.tmdb.org/t/p/w500' + ep.still_path) : ''
    }))
    seasonCache.set(key, eps)
    if (page === 'Details' && item && item.id === x.id) render()
    return eps
  } catch (_) {
    return []
  }
}

function planLabel(info) {
  if (!info || !info.plan) return 'No active plan'
  const names = { plan_mobile: 'Mobile', plan_basic: 'Basic', plan_standard: 'Standard', plan_premium: 'Premium' }
  const label = names[info.plan] || info.plan
  const status = String(info.status || '').toUpperCase()
  return label + (status ? ' · ' + status : '')
}

async function syncAccountAfterLogin() {
  if (!owner.startsWith('user:')) return
  try {
    const info = await rpc('account')
    accountInfo = info
    if (Array.isArray(info.items) && info.items.length) {
      profiles = info.items.slice(0, 5).map((p, i) => ({
        id: p.id,
        name: p.name || ('Profile ' + (i + 1)),
        avatar: p.kid ? 'kids' : avatars[i % avatars.length],
        avatarUrl: p.avatarUrl || '',
        genres: Array.isArray(p.genres) ? p.genres : [],
        auto: p.auto !== false,
        kid: !!p.kid,
        locked: !!p.locked,
        cloud: true
      }))
      save(profileKey(), profiles)
      const active = profiles.find(p => p.id === read(owner + ':active', profiles[0].id)) || profiles[0]
      profileIndex = profiles.indexOf(active)
    }
    toast('Signed in · ' + planLabel(info))
  } catch (e) {
    toast(e.message || 'Could not load cloud account.')
  }
  if (page === 'Profiles') render()
}

function deviceIdentity() {
  let id = read('desktop:deviceId', '')
  if (!id || !/^[A-Za-z0-9_-]{8,100}$/.test(id)) {
    id = 'win_' + crypto.randomUUID().replace(/-/g, '')
    save('desktop:deviceId', id)
  }
  return id
}

function isCloudProfile() {
  return owner.startsWith('user:') && profile && profile.cloud && !profile.locked
}

function mediaNumericId(x) {
  if (!x) return ''
  if (x.tm && /^[0-9]{1,10}$/.test(String(x.tm))) return String(x.tm)
  const m = String(x.id || '').match(/^(?:movie|tv)([0-9]{1,10})$/)
  return m ? m[1] : ''
}

let cloudWatchItems = []
function isComingSoon(x) {
  const rd = String(x?.releaseDate || '')
  return /^\d{4}-\d{2}-\d{2}$/.test(rd) && rd > new Date().toISOString().slice(0, 10)
}
function releaseBadge(x) {
  const rd = String(x?.releaseDate || '')
  if (!/^\d{4}-\d{2}-\d{2}$/.test(rd)) return ''
  const d = new Date(rd + 'T00:00:00Z')
  return d.toLocaleDateString('en-US', { month: 'short', day: 'numeric', timeZone: 'UTC' }).toUpperCase()
}
function isCloudAvatarUrl(u) {
  return typeof u === 'string' && /^https:\/\/[\w.-]+\.nflxso\.net\//.test(u)
}
function tmdbPathFromUrl(u) {
  const m = String(u || '').match(/\/t\/p\/[^/]+(\/[\w.-]+)$/)
  return m ? m[1] : ''
}
function fullTmdbUrl(pathOrUrl, size) {
  if (!pathOrUrl) return ''
  if (/^https:\/\//.test(pathOrUrl)) return pathOrUrl
  return /^\/[\w.-]+$/.test(pathOrUrl) ? ('https://image.tmdb.org/t/p/' + size + pathOrUrl) : ''
}
function tvMovieToDesktop(d) {
  const m = String(d.mediaId || d.movieId || '')
  if (!/^[0-9]{1,10}$/.test(m)) return null
  const isTv = String(d.type || d.mediaType || '').toLowerCase() === 'tv' || String(d.type || '').toLowerCase() === 'series'
  const poster = tmdbPathFromUrl(d.posterUrl) || (/^\/[\w.-]+$/.test(d.posterUrl || '') ? d.posterUrl : '')
  const backdrop = tmdbPathFromUrl(d.backdropUrl) || (/^\/[\w.-]+$/.test(d.backdropUrl || '') ? d.backdropUrl : '') || poster
  if (!backdrop && !poster) return null
  const id = (isTv ? 'tv' : 'movie') + m
  if (d.logoUrl && /^https:\/\/image\.tmdb\.org\//.test(d.logoUrl)) {
    logoCache[(isTv ? 'tv' : 'movie') + ':' + m] = d.logoUrl
  }
  return {
    id,
    tm: Number(m),
    title: d.title || d.name || 'Title',
    overview: d.description || '',
    poster: poster || backdrop,
    backdrop: backdrop || poster,
    type: isTv ? 'tv' : 'movie',
    year: String(d.year || ''),
    length: String(d.duration || ''),
    remote: true
  }
}
async function pullProfileCloudState() {
  if (!isCloudProfile()) return
  const pid = profile.id
  try {
    const [listDocs, watchDocs, flatWatchDocs, rateDocs] = await Promise.all([
      rpc('read', { profile: pid, collection: 'my_list' }).catch(() => []),
      rpc('read', { profile: pid, collection: 'continue_watching' }).catch(() => []),
      rpc('read', { profile: pid, collection: 'continue_watching_flat' }).catch(() => []),
      rpc('read', { profile: pid, collection: 'desktop_ratings' }).catch(() => [])
    ])
    if (profile.id !== pid || !owner.startsWith('user:')) return
    const cloudSaved = new Set(listDocs.map(d => {
      const m = String(d.mediaId || d.movieId || '')
      const local = all().find(y => String(y.tm) === m)
      return local ? local.id : ((d.mediaType === 'tv' || String(d.type).toLowerCase() === 'series' ? 'tv' : 'movie') + m)
    }).filter(Boolean))
    if (cloudSaved.size) saved = Array.from(new Set([...saved, ...cloudSaved]))

    // Merge both TV continue-watching locations; latest lastWatchedTimestamp wins, including isRemoved tombstones.
    const mergedWatch = new Map()
    for (const d of [...watchDocs, ...flatWatchDocs]) {
      const m = String(d.mediaId || d.movieId || '')
      if (!/^[0-9]{1,10}$/.test(m)) continue
      const ts = Number(d.lastWatchedTimestamp || 0)
      const prev = mergedWatch.get(m)
      if (!prev || ts >= Number(prev.lastWatchedTimestamp || 0)) mergedWatch.set(m, d)
    }
    const itemsMap = new Map()
    for (const [m, d] of mergedWatch) {
      const local = all().find(y => String(y.tm) === m)
      const isTv = String(d.type || d.mediaType || '').toLowerCase() === 'tv' || String(d.type || '').toLowerCase() === 'series'
      const key = local ? local.id : ((isTv ? 'tv' : 'movie') + m)
      const ts = Number(d.lastWatchedTimestamp || 0)
      if (d.isRemoved === true || d.isCompleted === true) {
        if (!historyMap[key] || ts >= (historyMap[key].time || 0)) delete historyMap[key]
        continue
      }
      const posSec = Number(d.positionSeconds || 0)
      const durSec = Number(d.durationSeconds || d.totalSeconds || 0)
      const at = Number(d.playbackPositionMs ?? d.positionMs ?? (posSec * 1000)) / 1000
      const dur = Number(d.durationMs ?? (durSec * 1000)) / 1000
      if (at <= 0) continue
      if (dur > 0 && at / dur > 0.96) {
        if (!historyMap[key] || ts >= (historyMap[key].time || 0)) delete historyMap[key]
        continue
      }
      if (!historyMap[key] || ts >= (historyMap[key].time || 0)) {
        historyMap[key] = {
          at,
          ratio: dur > 0 ? clamp(at / dur, 0, 1) : 0,
          time: ts || Date.now(),
          season: Number(d.season || d.seasonNumber || 1),
          episode: Number(d.episode || d.episodeNumber || 1),
          episodeName: String(d.episodeTitle || d.episodeName || '')
        }
      }
      if (!local) {
        const mapped = tvMovieToDesktop(d)
        if (mapped) itemsMap.set(mapped.id, mapped)
      }
    }
    cloudWatchItems = Array.from(itemsMap.values())
    save('logoCache', logoCache)

    for (const d of rateDocs) {
      const m = String(d.mediaId || '')
      const local = all().find(y => String(y.tm) === m)
      const key = local ? local.id : ((d.mediaType === 'tv' ? 'tv' : 'movie') + m)
      const r = Number(d.rating || 0)
      if (r === 1 || r === -1) ratings[key] = r
    }
    persist()
    if (page === 'Home' && !playing) render()
    rpc('viewing', { action: 'register', deviceId: deviceIdentity(), deviceKind: 'tv', name: 'NetflixPro Windows' }).catch(() => {})
  } catch (_) {}
}

function pushCloudList(x, inList) {
  if (!isCloudProfile()) return
  const media = mediaNumericId(x)
  if (!media) return
  if (inList) {
    rpc('write', {
      profile: profile.id,
      collection: 'my_list',
      media,
      data: { mediaType: x.type === 'tv' ? 'tv' : 'movie', title: x.title || '', addedAt: Date.now() }
    }).catch(() => {})
  } else {
    rpc('delete', { profile: profile.id, collection: 'my_list', media }).catch(() => {})
  }
}

let lastProgressPush = 0
function pushCloudProgress(x, at, duration, ended, force = false) {
  if (!isCloudProfile()) return
  const media = mediaNumericId(x)
  if (!media) return
  const now = Date.now()
  if (!force && !ended && now - lastProgressPush < 10000) return
  lastProgressPush = now
  const isTv = x.type === 'tv'
  const durMs = Math.round((Number.isFinite(duration) ? duration : 0) * 1000)
  const posMs = Math.round(Math.max(0, at) * 1000)
  const season = Number(x.season || 1)
  const episode = Number(x.episode || 1)
  const completed = ended || (durMs > 0 && posMs / durMs >= 0.96)
  // Keep local base-ID history entry in sync too so Home/Details Resume matches TV.
  const baseKey = (isTv ? 'tv' : 'movie') + media
  const localMatch = all().find(y => String(y.tm) === media)
  const targetKey = localMatch ? localMatch.id : baseKey
  if (completed && !isTv) {
    delete historyMap[targetKey]
    persist()
    rpc('delete', { profile: profile.id, collection: 'continue_watching', media }).catch(() => {})
    return
  }
  if (!completed && at > 0) {
    historyMap[targetKey] = { at, ratio: durMs > 0 ? clamp(posMs / durMs, 0, 1) : 0, time: now, season, episode }
    persist()
  }
  const posterUrl = fullTmdbUrl(x.poster || x.poster_file || '', 'w342')
  const backdropUrl = fullTmdbUrl(x.backdrop || x.backdrop_file || '', 'w1280')
  const logoUrl = getLogoUrl(x)
  rpc('write', {
    profile: profile.id,
    collection: 'continue_watching',
    media,
    data: {
      profileId: profile.id,
      mediaId: media,
      movieId: media,
      positionSeconds: Math.round(posMs / 1000),
      totalSeconds: Math.round(durMs / 1000),
      durationSeconds: Math.round(durMs / 1000),
      playbackPositionMs: posMs,
      positionMs: posMs,
      durationMs: durMs,
      lastWatchedTimestamp: now,
      isCompleted: completed,
      isRemoved: completed && !isTv,
      episodeId: isTv ? ('s' + season + '_e' + episode) : '',
      episodeTitle: String(x.episodeName || ''),
      episodeName: String(x.episodeName || ''),
      season,
      episode,
      title: String(x.title || '').replace(/\s+S\d+E\d+$/i, ''),
      description: String(x.overview || ''),
      posterUrl,
      backdropUrl,
      rating: String(x.rating || '13+'),
      year: String(x.year || ''),
      type: isTv ? 'Series' : 'Movie',
      duration: String(x.length || ''),
      logoUrl,
      syncedFromDevice: 'Windows Desktop'
    }
  }).catch(() => {})
}

function pushCloudRating(x, value) {
  if (!isCloudProfile()) return
  const media = mediaNumericId(x)
  if (!media) return
  if (!value) rpc('delete', { profile: profile.id, collection: 'desktop_ratings', media }).catch(() => {})
  else rpc('write', { profile: profile.id, collection: 'desktop_ratings', media, data: { rating: value, title: x.title || '', ratedAt: Date.now() } }).catch(() => {})
}

async function syncCloudProfiles(list, activeId) {
  if (!owner.startsWith('user:')) return
  try {
    const payload = {
      activeProfileId: activeId,
      profiles: list.slice(0, 5).map(p => ({
        id: p.id,
        name: p.name,
        isKids: !!p.kid,
        autoplayNext: p.auto !== false,
        favoriteGenres: Array.isArray(p.genres) ? p.genres.slice(0, 30) : []
      }))
    }
    await rpc('profiles', payload)
    toast('Profiles synced')
  } catch (e) {
    toast(e.message || 'Saved locally. Reconnect to sync profiles.')
  }
}

function stopLeaseHeartbeat(release = false) {
  clearInterval(leaseTimer)
  leaseTimer = null
  if (release && leaseActive) {
    leaseActive = false
    rpc('release').catch(() => {})
  }
}

function startLeaseHeartbeat() {
  stopLeaseHeartbeat(false)
  leaseActive = true
  leaseTimer = setInterval(() => {
    if (!playing || !playing.cloud || !owner.startsWith('user:')) {
      stopLeaseHeartbeat(false)
      return
    }
    rpc('renew').catch(e => {
      stopLeaseHeartbeat(false)
      if (playing && playing.cloud) {
        stopPlayer()
        toast(e.message || 'Screen lease expired.')
      }
    })
  }, 20000)
}

let playSeq = 0
async function startCloudStream(x, season = 0, episode = 0) {
  if (!owner.startsWith('user:')) {
    toast('Sign in to your Netflix Pro account to stream.')
    go('Auth')
    return
  }
  const tmdb = mediaNumericId(x)
  if (!tmdb) {
    toast('This title is not mapped to a streaming ID.')
    return
  }
  const seq = ++playSeq
  const isTv = x.type === 'tv'
  const sNum = isTv ? (season || 1) : 0
  const eNum = isTv ? (episode || 1) : 0
  const epTag = isTv ? (' S' + String(sNum).padStart(2, '0') + 'E' + String(eNum).padStart(2, '0')) : ''
  const target = {
    ...x,
    id: x.id + (isTv ? '_s' + sNum + 'e' + eNum : ''),
    title: x.title + epTag,
    cloud: true,
    season: sNum || 1,
    episode: eNum || 1
  }
  // Open player immediately with loading state — no blocking toast wait.
  openPlayerShell(target)
  try {
    const res = await rpc('play', {
      type: isTv ? 'tv' : 'movie',
      tmdb,
      title: x.title,
      year: String(x.year || ''),
      season: sNum,
      episode: eNum
    })
    if (seq !== playSeq || !playing || playing.id !== target.id) {
      if (seq !== playSeq) stopLeaseHeartbeat(true)
      return
    }
    if (res && res.url) {
      leaseActive = true
      startLeaseHeartbeat()
      play({ ...target, url: res.url })
      return
    }
    stopPlayer()
    toast('No verified stream available.')
  } catch (e) {
    if (seq !== playSeq) return
    stopPlayer()
    toast(e.message || 'Could not start stream.')
  }
}

async function openViewingModal(x) {
  if (!owner.startsWith('user:')) {
    toast('Sign in to use Watch Together and Send to TV.')
    go('Auth')
    return
  }
  layer.replaceChildren()
  const overlay = el(layer, 'div', 'shade')
  const box = el(overlay, 'div', 'pop', '<h2>Watch Together & TV</h2>')
  overlay.onclick = e => { if (e.target === overlay) back() }
  const info = el(box, 'p', '', 'Create or join a synced room, or send playback to a signed-in TV.')
  const codeInput = el(box, 'input', '')
  codeInput.placeholder = '10-character party code'
  codeInput.maxLength = 10
  const target = x && mediaNumericId(x) ? { kind: x.type === 'tv' ? 'tv' : 'movie', id: mediaNumericId(x), title: x.title, season: Number(x.season || 1), episode: Number(x.episode || 1) } : null
  const playback = () => ({ positionMs: Math.round((video.currentTime || 0) * 1000), durationMs: Math.round((Number.isFinite(video.duration) ? video.duration : 0) * 1000), playing: !video.paused, buffering: video.readyState < 3 })
  if (target) {
    button(box, 'Create party', async () => {
      try {
        partyState = await rpc('viewing', { action: 'create', deviceId: deviceIdentity(), deviceKind: 'tv', name: profile.name, target, playback: playback() })
        info.textContent = 'Party code: ' + partyState.roomCode
        toast('Party created: ' + partyState.roomCode)
      } catch (e) { toast(e.message) }
    }, 'share', 'pill active')
  }
  button(box, 'Join party', async () => {
    const code = codeInput.value.trim().toUpperCase()
    if (!/^[A-F0-9]{10}$/.test(code)) return toast('Enter the 10-character hex code.')
    try {
      partyState = await rpc('viewing', { action: 'join', deviceId: deviceIdentity(), deviceKind: 'tv', name: profile.name, roomCode: code })
      info.textContent = 'Joined ' + partyState.roomCode + ' · ' + (partyState.target?.title || '')
      toast('Joined party ' + partyState.roomCode)
    } catch (e) { toast(e.message) }
  }, 'right', 'pill')
  if (partyState && partyState.roomCode) {
    button(box, partyState.isHost ? 'End party' : 'Leave party', async () => {
      try {
        await rpc('viewing', { action: partyState.isHost ? 'end' : 'leave', deviceId: deviceIdentity(), deviceKind: 'tv', roomCode: partyState.roomCode })
        partyState = null
        toast('Party closed')
        back()
      } catch (e) { toast(e.message) }
    }, 'close', 'pill')
  }
  if (target) {
    button(box, 'Refresh TVs', async () => {
      try {
        const res = await rpc('viewing', { action: 'devices', deviceId: deviceIdentity(), deviceKind: 'tv' })
        tvDevices = res.devices || []
        info.textContent = tvDevices.length ? tvDevices.length + ' TV(s) online' : 'No signed-in TVs found.'
      } catch (e) { toast(e.message) }
    }, 'tv', 'pill')
    for (const d of tvDevices) {
      button(box, 'Send to ' + d.name, async () => {
        try {
          await rpc('viewing', { action: 'handoff', deviceId: deviceIdentity(), deviceKind: 'tv', targetDeviceId: d.id, target, positionMs: Math.round((video.currentTime || 0) * 1000) })
          toast('Sent to ' + d.name)
        } catch (e) { toast(e.message) }
      }, 'open', 'pill')
    }
  }
  button(box, 'Close', back, 'close', 'pill')
}
