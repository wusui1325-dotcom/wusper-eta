package com.wusper.eta.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationListener
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

@Stable
class AppModel(initial: Snapshot, onboardingDone: Boolean = true) {
    var onboardingDone by mutableStateOf(onboardingDone)
    var onboardingStep by mutableStateOf(0)
    var pinSupported by mutableStateOf(false)
    var pendingBootSnapshot: Boolean = false
    var started by mutableStateOf(false)
    /** False until the real content frame (board layout, Loading ETAs) may be revealed. */
    var splashReady by mutableStateOf(false)
    var tab by mutableStateOf(initial.tab)
    var filter by mutableStateOf(Filter.All)
    var lat by mutableStateOf(initial.lat)
    var lng by mutableStateOf(initial.lng)
    var radius by mutableStateOf(initial.radius)
    var openKey by mutableStateOf(initial.openKey)
    var stops by mutableStateOf(initial.stops)
    var mtr by mutableStateOf(initial.mtr)
    var lrt by mutableStateOf<List<Stop>>(emptyList())
    var fav by mutableStateOf(initial.fav)
    var recent by mutableStateOf(initial.recent)
    var help by mutableStateOf<Help?>(null)
    var showMap by mutableStateOf(false)
    var showSettings by mutableStateOf(false)
    var settingsSection by mutableStateOf<String?>(null)
    var widgetSizes by mutableStateOf(false)
    var widgetPage by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var searching by mutableStateOf(false)
    var searchFailed by mutableStateOf(false)
    var query by mutableStateOf("")
    var searchMode by mutableStateOf(SearchMode.Route)
    var foundStops by mutableStateOf<List<Stop>>(emptyList())
    var foundRoutes by mutableStateOf<List<Route>>(emptyList())
    var foundMtr by mutableStateOf<List<MtrStop>>(emptyList())
    var along by mutableStateOf<List<AlongStop>>(emptyList())
    var alongTitle by mutableStateOf("")
    var originText by mutableStateOf(initial.origin?.name.orEmpty())
    var destText by mutableStateOf(initial.dest?.name.orEmpty())
    var origin by mutableStateOf(initial.origin)
    var dest by mutableStateOf(initial.dest)
    var planMode by mutableStateOf(initial.planMode)
    var plan by mutableStateOf(initial.plan)
    var planFailed by mutableStateOf(false)
    var planUnavailable by mutableStateOf(false)
    var planPick by mutableStateOf("")
    var navHits by mutableStateOf<List<NavHit>>(emptyList())
    var bounds by mutableStateOf<List<BoundHit>>(emptyList())
    var shownBound by mutableStateOf<Map<String, BoundHit>>(emptyMap())
    var boundState by mutableStateOf<Map<String, EtaState>>(emptyMap())
    var boundEta by mutableStateOf<Map<String, List<EtaSlot>>>(emptyMap())
    val mtrSide = mutableStateMapOf<String, String>()
    val mtrLive = mutableStateMapOf<String, TrainBoard>()
    var detail by mutableStateOf<RouteFocus?>(null)
    var detailStops by mutableStateOf<List<DetailStop>>(emptyList())
    /** Real map path from eta-route-geometry Worker (Google). Empty = stop-to-stop fallback. */
    var detailPathPoints by mutableStateOf<List<Pair<Double, Double>>>(emptyList())
    val detailNext = mutableStateMapOf<String, EtaSlot?>()
    val detailTimes = mutableStateMapOf<String, List<EtaSlot>>()
    val detailTransfers = mutableStateMapOf<String, List<String>>()
    val detailFares = mutableStateMapOf<String, Double>()
    var routeFav by mutableStateOf<Set<String>>(emptySet())
    var savedRoutes by mutableStateOf<List<FavRoute>>(emptyList())
    var recentRoutes by mutableStateOf<List<FavRoute>>(emptyList())
    val favEta = mutableStateMapOf<String, List<EtaSlot>>()
    val etaState = mutableStateMapOf<String, EtaState>()
    val etaSlots = mutableStateMapOf<String, List<EtaSlot>>()
    var detailReady by mutableStateOf(false)
    var rail by mutableStateOf<RailFocus?>(null)
        private set
    // Bus stop opened from stop-name search; shown as its own stop board page.
    var stopPage by mutableStateOf<Stop?>(null)
        private set
    private var railFromSearch = false
    var atlas by mutableStateOf<RailAtlas?>(null)
        private set
    var railIndexVersion by mutableStateOf(0)
        private set
    var etaOrder by mutableStateOf(0)
    var mtrOrder by mutableStateOf(0)
    var favOrder by mutableStateOf(0)
    var lastUpdatedAt by mutableStateOf(initial.at)
    var refreshing by mutableStateOf(false)
    var planning by mutableStateOf(false)

    var bootAt: Long = SystemClock.elapsedRealtime()
    var boardWaitMs: Long = 0
    internal val statePlain = HashMap<String, EtaState>()
    internal val etaPlain = HashMap<String, List<EtaSlot>>()
    internal val mtrPlain = HashMap<String, TrainBoard>()
    internal val sidePlain = HashMap<String, String>()
    internal val favPlain = HashMap<String, List<EtaSlot>>()
    private val nonePlain = HashMap<String, Boolean>()
    private val mtrNone = HashMap<String, Boolean>()
    private val favNone = HashMap<String, Boolean>()
    private var savedAt: Long = initial.at
    private var index: MtrIndex? = null
    private var mainlandMetro: MainlandMetroIndex? = null
    private var light: LightRailIndex? = null
    private val lrtOpposite = HashMap<String, BoundHit>()
    private var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val api by lazy { TransitApi() }
    private val writer by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "wusper-snapshot").apply { isDaemon = true }
        }
    }
    private var etaJob: Job? = null
    private var mtrJob: Job? = null
    private var favJob: Job? = null
    private var persistJob: Job? = null
    private var persistDirty = false
    private var searchJob: Job? = null
    private var placeJob: Job? = null
    private var planJob: Job? = null
    private var loggedEta = false
    private var lastSearch: SearchBundle? = null
    private var remembered = emptyList<Route>()
    private var fixListener: LocationListener? = null
    private var locationJob: Job? = null
    private val flipGen = HashMap<String, Int>()
    private var detailToken = 0
    private var detailJob: Job? = null
    private var detailRefreshJob: Job? = null
    private var nearbyJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var foreground = false
    private var lastBusSyncAt = 0L
    private var lastMtrSyncAt = 0L
    private var lastFavSyncAt = 0L
    private val transferPending = HashSet<String>()

    val openStop: Stop? get() = stops.firstOrNull { it.key == openKey }

    /**
     * Applies the cached board layout and saved/recent routes before the first composition.
     * Arrival times are always Loading — never previous-session ETA values.
     */
    fun applyLocalBoot(
        bootSnap: Snapshot?,
        favIds: Set<String>,
        saved: List<FavRoute>,
        recentRows: List<FavRoute>,
    ) {
        routeFav = favIds
        savedRoutes = saved
        recentRoutes = recentRows
        if (bootSnap == null) return
        val clean = bootSnap.cleared()
        val hasBoard = clean.stops.isNotEmpty() || clean.mtr.isNotEmpty() || clean.fav.isNotEmpty()
        if (!hasBoard && !pendingBootSnapshot) return
        pendingBootSnapshot = false
        tab = clean.tab
        lat = clean.lat
        lng = clean.lng
        radius = clean.radius
        openKey = clean.openKey
        stops = clean.stops
        mtr = clean.mtr
        fav = clean.fav
        recent = clean.recent
        origin = clean.origin
        dest = clean.dest
        originText = clean.origin?.name.orEmpty()
        destText = clean.dest?.name.orEmpty()
        planMode = clean.planMode
        plan = clean.plan
        // at=0: UI treats arrivals as not yet updated this launch.
        lastUpdatedAt = clean.at
        savedAt = clean.at
    }


    fun start(context: Context) {
        if (started) {
            splashReady = true
            return
        }
        started = true
        app = context.applicationContext
        scope.launch {
            val ctx = app ?: return@launch
            if (pendingBootSnapshot) {
                pendingBootSnapshot = false
                val bootSnap = withContext(Dispatchers.IO) { com.wusper.eta.Boot.await() }.cleared()
                val hasBoard = bootSnap.stops.isNotEmpty() || bootSnap.mtr.isNotEmpty() || bootSnap.fav.isNotEmpty()
                if (hasBoard) {
                    tab = bootSnap.tab
                    lat = bootSnap.lat
                    lng = bootSnap.lng
                    radius = bootSnap.radius
                    openKey = bootSnap.openKey
                    stops = bootSnap.stops
                    mtr = bootSnap.mtr
                    fav = bootSnap.fav
                    recent = bootSnap.recent
                    origin = bootSnap.origin
                    dest = bootSnap.dest
                    originText = bootSnap.origin?.name.orEmpty()
                    destText = bootSnap.dest?.name.orEmpty()
                    planMode = bootSnap.planMode
                    plan = bootSnap.plan
                    lastUpdatedAt = bootSnap.at
                    savedAt = bootSnap.at
                }
            }
            // Board layout is ready (Loading ETAs). Do not hold splash for network.
            splashReady = true
            val bootNow = SystemClock.elapsedRealtime()
            // Reuse Boot's background read when applyLocalBoot did not already populate saved/recent routes.
            val prefsJob = launch {
                if (savedRoutes.isEmpty() && routeFav.isEmpty() && recentRoutes.isEmpty()) {
                    val prefsTriple = withContext(Dispatchers.IO) {
                        com.wusper.eta.Boot.awaitLocal()
                        var saved = com.wusper.eta.Boot.savedRoutes ?: UiPrefs.savedRoutes(ctx)
                        var recents = com.wusper.eta.Boot.recentRoutes ?: UiPrefs.recentRoutes(ctx)
                        if (com.wusper.eta.Boot.savedRoutes == null || com.wusper.eta.Boot.recentRoutes == null) {
                            BusLocale.warmFavorites(saved + recents)
                            saved = BusLocale.localizeFavs(saved)
                            recents = BusLocale.localizeFavs(recents)
                        }
                        val favIds = com.wusper.eta.Boot.routeFav
                            ?: if (saved.isNotEmpty()) saved.map { it.id }.toSet() else UiPrefs.routeFavorites(ctx)
                        Triple(favIds, saved, recents)
                    }
                    routeFav = prefsTriple.first
                    savedRoutes = prefsTriple.second
                    recentRoutes = prefsTriple.third
                }
            }
            launch(Dispatchers.IO) {
                val supported = try {
                    com.wusper.eta.widget.EtaWidgets.pinSupported(ctx)
                } catch (_: Exception) {
                    false
                }
                withContext(Dispatchers.Main) { pinSupported = supported }
            }
            // Prioritize the visible tab and stamp last*SyncAt so Activity.onStart -> onForeground()
            // never cancels and duplicates the cold-start ETA wave.
            when (tab) {
                Tab.Bus -> {
                    lastBusSyncAt = bootNow
                    pullLocation()
                    launch { refreshVisibleEtas() }
                    launch {
                        delay(250)
                        enrichCoords()
                    }
                    launch {
                        delay(450)
                        ensureMtrIndex()
                        lastMtrSyncAt = SystemClock.elapsedRealtime()
                        refreshMtr()
                    }
                    launch {
                        delay(450)
                        ensureLightIndex()
                        refreshLrt()
                    }
                }
                Tab.Mtr -> {
                    lastMtrSyncAt = bootNow
                    launch {
                        ensureMtrIndex()
                        refreshMtr()
                    }
                    launch {
                        ensureLightIndex()
                        refreshLrt()
                    }
                    pullLocation()
                }
                Tab.Saved -> {
                    lastFavSyncAt = bootNow
                    launch {
                        prefsJob.join()
                        refreshFavEtas()
                    }
                    launch { ensureMtrIndex() }
                    launch { ensureLightIndex() }
                    pullLocation()
                }
                Tab.Search, Tab.Nav -> {
                    remembered = withContext(Dispatchers.IO) { RouteMemory.read(ctx) }
                    launch { ensureMtrIndex() }
                    launch { ensureLightIndex() }
                    pullLocation()
                }
            }
            val pending = query
            if (pending.isNotBlank()) {
                val cached = lastSearch
                if (!searching && !searchFailed && cached != null) publishSearch(cached, pending)
                else publishSearch(localBundle(pending), pending)
            }
            if (tab != Tab.Search && tab != Tab.Nav) {
                launch(Dispatchers.IO) {
                    delay(550)
                    val mem = RouteMemory.read(ctx)
                    withContext(Dispatchers.Main) { remembered = mem }
                }
            }
            if (tab != Tab.Saved) {
                launch {
                    delay(750)
                    prefsJob.join()
                    lastFavSyncAt = SystemClock.elapsedRealtime()
                    refreshFavEtas()
                }
            }
            // Widget refresh is not needed for first paint — defer a few seconds.
            launch(Dispatchers.IO) {
                delay(3_000)
                com.wusper.eta.widget.EtaWidgets.refreshAll(ctx)
            }
            // Cold start: onStart already set foreground before start(); start periodic loop only.
            if (foreground) {
                startAutoRefreshLoop()
            }
        }
    }

    private suspend fun ensureMtrIndex() {
        val ctx = app ?: return
        if (index == null) {
            index = withContext(Dispatchers.IO) { com.wusper.eta.Boot.getOrLoadIndex(ctx) ?: MtrIndex.load(ctx) }
            railIndexVersion++
        }
        val region = detectTransitRegion(lat, lng)
        if ((region == TransitRegion.SZ || region == TransitRegion.GZ) && mainlandMetro == null) {
            mainlandMetro = withContext(Dispatchers.IO) { MainlandMetroIndex.load(ctx) }
            railIndexVersion++
        }
    }

    private suspend fun ensureMainlandMetro() {
        if (mainlandMetro != null) return
        val ctx = app ?: return
        mainlandMetro = withContext(Dispatchers.IO) { MainlandMetroIndex.load(ctx) }
        railIndexVersion++
    }

    private suspend fun ensureLightIndex() {
        if (light != null) return
        val ctx = app ?: return
        light = withContext(Dispatchers.IO) { LightRailIndex.load(ctx) }
        railIndexVersion++
    }

    fun onForeground() {
        foreground = true
        if (!started) return
        startAutoRefreshLoop()
        refreshActiveSurface(force = false)
    }

    fun onBackground() {
        foreground = false
        autoRefreshJob?.cancel()
        autoRefreshJob = null
        stopLocationUpdates()
    }

    private fun startAutoRefreshLoop() {
        if (autoRefreshJob?.isActive == true) return
        autoRefreshJob = scope.launch {
            while (foreground) {
                delay(AUTO_REFRESH_MS)
                if (!foreground) break
                if (showSettings || widgetPage) continue
                refreshActiveSurface(force = true)
            }
        }
    }

    private fun refreshActiveSurface(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (detail != null) {
            refreshDetailEtas()
            return
        }
        when (tab) {
            Tab.Bus -> {
                if (force || now - lastBusSyncAt >= STALE_MS) {
                    lastBusSyncAt = now
                    refreshVisibleEtas()
                    refreshShownBounds(lrtOnly = false)
                }
            }
            Tab.Mtr -> {
                if (force || now - lastMtrSyncAt >= STALE_MS) {
                    lastMtrSyncAt = now
                    scope.launch {
                        ensureMtrIndex()
                        refreshMtr()
                    }
                    scope.launch {
                        ensureLightIndex()
                        refreshLrtLive()
                    }
                    refreshShownBounds(lrtOnly = true)
                }
            }
            Tab.Saved -> {
                if (force || now - lastFavSyncAt >= STALE_MS) {
                    lastFavSyncAt = now
                    refreshFavEtas()
                }
            }
            Tab.Search, Tab.Nav -> Unit
        }
    }

    private fun markUpdated(force: Boolean = false) {
        val now = System.currentTimeMillis()
        savedAt = now
        if (force || lastUpdatedAt == 0L || now - lastUpdatedAt >= 800L) {
            lastUpdatedAt = now
        }
    }

    fun select(next: Tab) {
        tab = next
        showMap = false
        showSettings = false
        widgetPage = false
        widgetSizes = false
        val now = SystemClock.elapsedRealtime()
        when (next) {
            Tab.Saved -> {
                lastFavSyncAt = now
                refreshFavEtas()
            }
            Tab.Bus -> if (now - lastBusSyncAt >= STALE_MS) {
                lastBusSyncAt = now
                refreshVisibleEtas()
                refreshShownBounds(lrtOnly = false)
            }
            Tab.Mtr -> if (now - lastMtrSyncAt >= STALE_MS) {
                lastMtrSyncAt = now
                scope.launch {
                    ensureMtrIndex()
                    refreshMtr()
                }
                scope.launch {
                    ensureLightIndex()
                    refreshLrtLive()
                }
                refreshShownBounds(lrtOnly = true)
            }
            Tab.Search, Tab.Nav -> Unit
        }
        persist()
    }

    fun openSettings() {
        showSettings = true
        settingsSection = null
        showMap = false
        widgetSizes = false
    }

    fun closeSettings() {
        showSettings = false
        settingsSection = null
        widgetPage = false
    }

    fun openMap() {
        showMap = true
    }

    fun closeMap() {
        showMap = false
    }

    private var railBeforeStation: RailFocus? = null

    fun openLocalMap(vector: Boolean = false) {
        showMap = false
        showSettings = false
        settingsSection = null
        widgetSizes = false
        widgetPage = false
        detail = null
        railBeforeStation = null
        rail = RailFocus.Map(light = false, vector = vector)
        ensureAtlas()
        scope.launch {
            ensureMtrIndex()
            ensureLightIndex()
        }
    }

    fun showRailMap(light: Boolean, vector: Boolean = false) {
        val nextLight = if (vector) false else light
        rail = RailFocus.Map(light = nextLight, vector = vector)
        ensureAtlas()
        if (vector) {
            scope.launch { ensureMtrIndex() }
        }
    }

    fun openNation() {
        showMap = false
        showSettings = false
        settingsSection = null
        widgetSizes = false
        widgetPage = false
        detail = null
        railBeforeStation = null
        rail = RailFocus.Nation
    }

    fun openMetro(id: String, key: String, name: String) {
        if (id.isBlank() || key.isBlank()) return
        railBeforeStation = null
        if (id == "8100") {
            ensureAtlas()
            scope.launch { ensureMtrIndex() }
        }
        val ctx = app
        val cached = MetroStore.cachedOfficialCityIds()
        if (cached != null) {
            rail = RailFocus.Metro(id, key, name, vector = id !in cached)
            return
        }
        if (ctx == null) {
            rail = RailFocus.Metro(id, key, name, vector = true)
            return
        }
        // First open: check official poster availability on IO without blocking startup.
        scope.launch {
            val allowed = withContext(Dispatchers.IO) { MetroStore.officialCityIds(ctx) }
            rail = RailFocus.Metro(id, key, name, vector = id !in allowed)
        }
    }

    fun showMetroVector(vector: Boolean) {
        val page = rail as? RailFocus.Metro ?: return
        val allowed = MetroStore.cachedOfficialCityIds()
        val nextVector = if (allowed != null && page.id !in allowed) true else vector
        rail = page.copy(vector = nextVector)
        if (page.id == "8100" && nextVector) {
            ensureAtlas()
            scope.launch { ensureMtrIndex() }
        }
    }

    fun openRailStation(kind: String, id: String) {
        val current = rail
        if (current is RailFocus.Map || current is RailFocus.Metro) {
            railBeforeStation = current
        }
        val lightMap = (current as? RailFocus.Map)?.light == true
        railFromSearch = false
        rail = RailFocus.Station(kind, id, lightMap)
        ensureAtlas()
        scope.launch {
            if (kind == "LRT") ensureLightIndex() else ensureMtrIndex()
            if (isMainlandMetroStationId(id)) ensureMainlandMetro()
        }
    }

    // Opens a rail station page directly (e.g. from search); back returns to where it was opened.
    fun openRailStationFromSearch(kind: String, id: String) {
        if (id.isBlank()) return
        stopPage = null
        railBeforeStation = null
        railFromSearch = true
        rail = RailFocus.Station(kind, id, kind == "LRT")
        ensureAtlas()
        scope.launch {
            if (kind == "LRT") ensureLightIndex() else ensureMtrIndex()
            if (isMainlandMetroStationId(id)) ensureMainlandMetro()
        }
    }

    fun closeRail() {
        if (railFromSearch && rail is RailFocus.Station) {
            railFromSearch = false
            railBeforeStation = null
            rail = null
            return
        }
        rail = when (val page = rail) {
            is RailFocus.Station -> {
                val back = railBeforeStation
                railBeforeStation = null
                back ?: RailFocus.Map(page.lightMap)
            }
            is RailFocus.Metro -> {
                railBeforeStation = null
                RailFocus.Nation
            }
            else -> {
                railBeforeStation = null
                null
            }
        }
    }

    fun openHeavyLine(code: String, name: String) {
        openDetail(RouteFocus.Mtr(code, name, "up"))
    }

    fun openLightRoute(route: String, dir: String, dest: String, stopId: String) {
        openDetail(
            RouteFocus.Bus(
                Route(
                    co = "LRT",
                    route = route,
                    dir = dir.ifBlank { "1" },
                    serviceType = "1",
                    dest = dest,
                    stopId = stopId,
                    routeId = "",
                    region = "",
                    state = EtaState.Loading,
                    etas = emptyList(),
                ),
            ),
        )
    }

    fun heavyStations(): List<MtrIndex.Station> {
        @Suppress("UNUSED_VARIABLE")
        val rev = railIndexVersion
        return index?.stations.orEmpty()
    }

    fun heavyStation(id: String): MtrIndex.Station? {
        @Suppress("UNUSED_VARIABLE")
        val rev = railIndexVersion
        if (isMainlandMetroStationId(id)) return mainlandMetro?.station(id)
        return index?.station(id) ?: mainlandMetro?.station(id)
    }

    fun heavyStationByName(nameTc: String, nameEn: String = ""): MtrIndex.Station? {
        @Suppress("UNUSED_VARIABLE")
        val rev = railIndexVersion
        val loaded = index ?: return null
        return resolveHkStation(nameTc, nameEn, loaded)
    }

    fun lightStops(): List<LightRailIndex.Stop> {
        @Suppress("UNUSED_VARIABLE")
        val rev = railIndexVersion
        return light?.stops.orEmpty()
    }

    fun lightStop(id: String): LightRailIndex.Stop? {
        @Suppress("UNUSED_VARIABLE")
        val rev = railIndexVersion
        return light?.byId(id)
    }

    fun exitsOf(id: String): List<RailExit> = if (id.isBlank()) emptyList() else atlas?.exits?.get(id).orEmpty()

    private fun ensureAtlas() {
        if (atlas != null) return
        val ctx = app ?: return
        scope.launch(Dispatchers.IO) {
            val loaded = try {
                RailAtlas.load(ctx)
            } catch (_: Exception) {
                return@launch
            }
            withContext(Dispatchers.Main) {
                if (atlas == null) atlas = loaded
            }
        }
    }

    fun flipBus(origin: Route) {
        val id = origin.key
        if (origin.co == "LRT") {
            val generation = (flipGen[id] ?: 0) + 1
            flipGen[id] = generation
            if (shownBound.containsKey(id)) {
                shownBound = shownBound - id
                return
            }
            val other = lrtOpposite[id] ?: return
            adoptBound(id, other, generation)
            return
        }
        val generation = (flipGen[id] ?: 0) + 1
        flipGen[id] = generation
        if (shownBound.containsKey(id)) {
            shownBound = shownBound - id
            return
        }
        val local = otherBound(bounds, origin)
        if (local != null) {
            adoptBound(id, local, generation)
            return
        }
        scope.launch {
            val remote = try {
                api.otherBound(origin, lat, lng)
            } catch (_: Exception) {
                null
            } ?: return@launch
            if (flipGen[id] != generation) return@launch
            adoptBound(id, remote, generation)
        }
    }

    fun flipMtr(sta: String, line: String) {
        val id = "$sta|$line"
        val item = mtr.firstOrNull { it.sta == sta }?.lines?.firstOrNull { it.code == line }
        val board = mtrPlain[id]
        val up = board?.up ?: item?.up.orEmpty()
        val down = board?.down ?: item?.down.orEmpty()
        val current = mtrSide[id] ?: if (up.isEmpty() && down.isEmpty()) "up" else preferredMtrSide(up, down)
        val next = if (current == "up") "down" else "up"
        mtrSide[id] = next
        sidePlain[id] = next
        mtrOrder++
    }

    private fun adoptBound(id: String, hit: BoundHit, generation: Int) {
        if (flipGen[id] != generation) return
        shownBound = shownBound + (id to hit)
        boundState = boundState + (id to EtaState.Loading)
        scope.launch(Dispatchers.IO) {
            val slots = try {
                if (hit.co == "LRT") lrtEta(hit.stopId, hit.route, hit.dest) else api.live(hit.asRoute())
            } catch (_: Exception) {
                null
            }
            withContext(Dispatchers.Main) {
                if (flipGen[id] != generation || shownBound[id] != hit) return@withContext
                if (slots == null) {
                    boundState = boundState + (id to EtaState.Failed)
                } else {
                    boundState = boundState + (id to EtaState.Ready)
                    boundEta = boundEta + (id to slots)
                }
            }
        }
    }

    fun choose(next: Filter) {
        filter = next
    }

    fun radiusIn() {
        radius = if (radius > 400) 400 else 250
        refreshNearby()
    }

    fun radiusOut() {
        radius = if (radius < 400) 400 else 800
        refreshNearby()
    }

    fun refresh() {
        failed = false
        refreshing = true
        val now = SystemClock.elapsedRealtime()
        if (detail != null) {
            refreshDetailEtas(manual = true)
            return
        }
        when (tab) {
            Tab.Saved -> {
                lastFavSyncAt = now
                refreshFavEtas(manual = true)
            }
            Tab.Mtr -> {
                lastMtrSyncAt = now
                scope.launch {
                    try {
                        coroutineScope {
                            launch { refreshMtr() }
                            launch { refreshLrtLive() }
                        }
                        refreshShownBounds(lrtOnly = true)
                    } finally {
                        refreshing = false
                    }
                }
            }
            Tab.Search -> {
                val value = query
                if (value.isBlank()) {
                    refreshing = false
                } else {
                    scope.launch {
                        try {
                            searching = true
                            searchFailed = false
                            val region = detectTransitRegion(lat, lng)
                            if (region == TransitRegion.SZ || region == TransitRegion.GZ) ensureMainlandMetro()
                            val bundle = try {
                                api.search(value, lat, lng)
                            } catch (_: Exception) {
                                null
                            }
                            if (query == value) {
                                if (bundle != null) {
                                    searching = false
                                    searchFailed = false
                                    rememberRoutes(bundle.routes)
                                    val idx = index
                                    val extraMetro = if (region == TransitRegion.SZ || region == TransitRegion.GZ) {
                                        mainlandMetro?.search(region, value).orEmpty()
                                    } else {
                                        emptyList()
                                    }
                                    val placed = bundle.copy(
                                        mtr = (extraMetro + bundle.mtr.map { station ->
                                            val geo = idx?.stations?.firstOrNull { it.sta == station.sta }
                                            if (geo == null) station else station.copy(lat = geo.lat, lng = geo.lng, nameEn = station.nameEn)
                                        }).distinctBy { it.sta },
                                    )
                                    publishSearch(placed, value)
                                } else {
                                    searching = false
                                    publishSearch(localBundle(value), value)
                                    searchFailed = true
                                }
                            }
                        } finally {
                            refreshing = false
                        }
                    }
                }
            }
            Tab.Nav -> {
                if (origin == null || dest == null) {
                    refreshing = false
                } else {
                    scope.launch {
                        try {
                            runPlan()
                            planJob?.join()
                        } finally {
                            refreshing = false
                        }
                    }
                }
            }
            Tab.Bus -> {
                lastBusSyncAt = now
                refreshNearby(manual = true)
                refreshShownBounds(lrtOnly = false)
            }
        }
    }

    private fun refreshShownBounds(lrtOnly: Boolean) {
        val entries = shownBound.entries.toList()
        if (entries.isEmpty()) return
        entries.forEach { (id, hit) ->
            if (lrtOnly && hit.co != "LRT") return@forEach
            if (!lrtOnly && hit.co == "LRT") return@forEach
            val generation = flipGen[id] ?: 0
            scope.launch(Dispatchers.IO) {
                val slots = try {
                    if (hit.co == "LRT") lrtEta(hit.stopId, hit.route, hit.dest) else api.live(hit.asRoute())
                } catch (_: Exception) {
                    null
                }
                if (slots != null) {
                    withContext(Dispatchers.Main) {
                        if ((flipGen[id] ?: 0) != generation || shownBound[id] != hit) return@withContext
                        boundState = boundState + (id to EtaState.Ready)
                        boundEta = boundEta + (id to slots)
                        markUpdated()
                    }
                }
            }
        }
    }

    private fun refreshDetailEtas(manual: Boolean = false) {
        val focus = detail ?: run {
            if (manual) refreshing = false
            return
        }
        val stopsSnapshot = detailStops
        if (stopsSnapshot.isEmpty()) {
            if (manual) refreshing = false
            return
        }
        val token = detailToken
        detailRefreshJob?.cancel()
        detailRefreshJob = scope.launch {
            try {
                if (focus is RouteFocus.Mtr && isMainlandMetroCode(focus.code)) {
                    val reg = if (focus.code.startsWith("SZM:", ignoreCase = true)) TransitRegion.SZ else TransitRegion.GZ
                    MainlandMetroSchedule.ensureLoaded(reg)
                    if (token == detailToken) {
                        val destName = stopsSnapshot.lastOrNull()?.name.orEmpty()
                        stopsSnapshot.forEachIndexed { idx, stop ->
                            val slots = if (idx == stopsSnapshot.lastIndex) {
                                listOf(EtaSlot(null, false))
                            } else {
                                MainlandMetroSchedule.scheduledSlots(reg, focus.code, focus.name, stop.name, destName, idx)
                            }
                            publishDetailEta(token, stop.id, slots)
                        }
                        markUpdated(force = true)
                    }
                    return@launch
                }

                if (focus is RouteFocus.Bus && isMainlandBusCo(focus.route.co)) {
                    val targetStop = stopsSnapshot.firstOrNull { it.id == focus.focusStopId }
                        ?: nearestStop(stopsSnapshot, lat, lng)
                        ?: stopsSnapshot.firstOrNull()
                    val targetOrder = targetStop?.seq ?: focus.route.serviceType.toIntOrNull() ?: 1
                    val batch = try {
                        MainlandBusClient.routeStopEtas(focus.route, targetOrder = targetOrder, force = true)
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    if (token == detailToken) {
                        stopsSnapshot.forEach { stop ->
                            val slots = batch[stop.id] ?: listOf(EtaSlot(null, false))
                            publishDetailEta(token, stop.id, slots)
                        }
                        if (targetStop != null) {
                            val exact = try {
                                MainlandBusClient.live(
                                    focus.route.copy(stopId = targetStop.id, serviceType = targetStop.seq.toString()),
                                    force = true,
                                )
                            } catch (_: Exception) {
                                null
                            }
                            if (exact != null && exact.any { it.minutes != null }) {
                                publishDetailEta(token, targetStop.id, exact)
                            }
                        }
                        markUpdated(force = true)
                    }
                    return@launch
                }

                if (focus is RouteFocus.Mtr && index == null) ensureMtrIndex()
                val gate = Semaphore(8)
                coroutineScope {
                    stopsSnapshot.forEach { stop ->
                        launch(Dispatchers.IO) {
                            gate.withPermit {
                                if (token != detailToken) return@withPermit
                                val slots = try {
                                    when (focus) {
                                        is RouteFocus.Bus -> {
                                            if (focus.route.co == "LRT") {
                                                lrtEta(stop.id, focus.route.route, focus.route.dest)
                                            } else {
                                                api.live(focus.route.copy(stopId = stop.id))
                                            }
                                        }
                                        is RouteFocus.Mtr -> {
                                            val idx = index ?: return@withPermit
                                            val pair = api.mtr(focus.code, stop.id, idx::name)
                                            val trains = if (focus.side == "down") pair.second else pair.first
                                            trains.map { EtaSlot(it.minutes, it.scheduled) }
                                        }
                                    }
                                } catch (_: Exception) {
                                    null
                                }
                                withContext(Dispatchers.Main) {
                                    publishDetailEta(token, stop.id, slots)
                                }
                            }
                        }
                    }
                }
                if (token == detailToken) markUpdated(force = true)
            } finally {
                if (manual) refreshing = false
            }
        }
    }

    fun openDetail(focus: RouteFocus) {
        detailToken += 1
        val token = detailToken
        detail = focus
        detailStops = emptyList()
        detailPathPoints = emptyList()
        detailNext.clear()
        detailTimes.clear()
        detailTransfers.clear()
        detailFares.clear()
        transferPending.clear()
        detailReady = false
        showSettings = false
        showMap = false
        widgetPage = false
        app?.let { ctx ->
            val used = focus.asUsage()
            RouteUsage.record(ctx, used)
            recentRoutes = (listOf(used) + recentRoutes.filterNot { it.id == used.id }).take(10)
            UiPrefs.setRecentRoutes(ctx, recentRoutes)
            scope.launch(Dispatchers.IO) { com.wusper.eta.widget.EtaWidgets.refreshAll(ctx) }
        }
        detailJob?.cancel()
        detailJob = scope.launch {
            when (focus) {
                is RouteFocus.Bus -> loadBusDetail(focus.route, token)
                is RouteFocus.Mtr -> loadMtrDetail(focus, token)
            }
        }
    }

    fun openWidget(intent: Intent?) {
        val marker = intent?.getStringExtra(com.wusper.eta.widget.EtaWidgets.EXTRA) ?: return
        if (marker.isBlank()) return
        val line = intent.getStringExtra("line").orEmpty()
        val company = intent.getStringExtra("co").orEmpty()
        val focus = if (line.isNotBlank()) {
            RouteFocus.Mtr(
                line,
                intent.getStringExtra("title").orEmpty().ifBlank { line },
                intent.getStringExtra("side").orEmpty().ifBlank { "up" },
                intent.getStringExtra("sid").orEmpty(),
            )
        } else {
            val code = intent.getStringExtra("route").orEmpty()
            if (code.isBlank()) return
            RouteFocus.Bus(
                Route(
                    co = company,
                    route = code,
                    dir = intent.getStringExtra("dir").orEmpty(),
                    serviceType = intent.getStringExtra("st").orEmpty().ifBlank { "1" },
                    dest = intent.getStringExtra("dest").orEmpty(),
                    stopId = intent.getStringExtra("sid").orEmpty(),
                    routeId = intent.getStringExtra("rid").orEmpty(),
                    region = intent.getStringExtra("region").orEmpty(),
                    state = EtaState.Loading,
                    etas = emptyList(),
                ),
            )
        }
        tab = if (line.isNotBlank() || company == "LRT") Tab.Mtr else Tab.Bus
        openDetail(focus)
    }

    fun closeDetail() {
        detailToken += 1
        detailJob?.cancel()
        detailRefreshJob?.cancel()
        detail = null
        refreshing = false
    }

    fun switchDetailDirection() {
        val focus = detail ?: return
        when (focus) {
            is RouteFocus.Bus -> {
                if (focus.route.co == "LRT") {
                    val other = light?.opposite(focus.route.stopId, focus.route.route, focus.route.dir) ?: return
                    openDetail(
                        RouteFocus.Bus(
                            focus.route.copy(
                                dir = other.dir,
                                dest = other.dest(),
                                state = EtaState.Loading,
                                etas = emptyList(),
                            ),
                        ),
                    )
                    return
                }
                val local = otherBound(bounds, focus.route)
                if (local != null) {
                    openDetail(RouteFocus.Bus(local.asRoute()))
                    return
                }
                scope.launch {
                    val remote = try {
                        api.otherBound(focus.route, lat, lng)
                    } catch (_: Exception) {
                        null
                    } ?: return@launch
                    if (detail?.favId == focus.favId) openDetail(RouteFocus.Bus(remote.asRoute()))
                }
            }
            is RouteFocus.Mtr -> openDetail(focus.copy(side = if (focus.side == "down") "up" else "down"))
        }
    }

    fun ensureTransfers(stopId: String) {
        if (detailTransfers.containsKey(stopId) || stopId in transferPending) return
        val focus = detail ?: return
        val stop = detailStops.firstOrNull { it.id == stopId } ?: return
        val token = detailToken
        transferPending.add(stopId)
        scope.launch {
            val names = try {
                when (focus) {
                    is RouteFocus.Bus -> if (focus.route.co == "LRT") lrtTransfers(focus.route, stop) else busTransfers(focus.route, stop)
                    is RouteFocus.Mtr -> mtrTransfers(focus, stop)
                }
            } catch (_: Exception) {
                if (token == detailToken) transferPending.remove(stopId)
                return@launch
            }
            if (token == detailToken) detailTransfers[stopId] = names
        }
    }

    private fun lrtTransfers(route: Route, stop: DetailStop): List<String> {
        val here = light?.byId(stop.id) ?: return emptyList()
        return here.routes.map { it.route }
            .filter { it.isNotBlank() && it != route.route }
            .distinct()
            .take(8)
    }

    private suspend fun busTransfers(route: Route, stop: DetailStop): List<String> {
        val full = api.routesAt(lat, lng, stop.id, route.co) ?: return emptyList()
        return full.routes.map { it.route }
            .filter { it.isNotBlank() && it != route.route }
            .distinct()
            .take(8)
    }

    private fun mtrTransfers(focus: RouteFocus.Mtr, stop: DetailStop): List<String> {
        if (isMainlandMetroCode(focus.code)) {
            return mainlandMetro?.transfersAt(focus.code, stop.id).orEmpty()
        }
        val station = index?.stations?.firstOrNull { it.sta == stop.id } ?: return emptyList()
        return station.lines.zip(station.lineNames)
            .filter { it.first != focus.code }
            .map { it.second }
            .distinct()
    }

    fun completeOnboarding() {
        onboardingDone = true
        app?.let { UiPrefs.setOnboardingDone(it, true) }
    }

    fun reopenOnboarding() {
        showSettings = false
        onboardingStep = 0
        onboardingDone = false
    }

    fun isStopFav(focus: RouteFocus, stopId: String): Boolean =
        focus.stopFavId(stopId) in routeFav

    fun toggleStopFav(stop: DetailStop) {
        val focus = detail ?: return
        val ctx = app ?: return
        val id = focus.stopFavId(stop.id)
        if (id in routeFav) {
            routeFav = routeFav - id
            savedRoutes = savedRoutes.filterNot { it.id == id }
            favEta.remove(id)
            favPlain.remove(id)
            favNone.remove(id)
        } else {
            val row = rememberStopFav(focus, stop)
            routeFav = routeFav + id
            savedRoutes = listOf(row) + savedRoutes.filterNot { it.id == id }
            refreshFavEtas()
        }
        UiPrefs.setRouteFavorites(ctx, routeFav)
        UiPrefs.setSavedRoutes(ctx, savedRoutes)
    }

    fun removeSavedRoute(id: String) {
        val ctx = app ?: return
        routeFav = routeFav - id
        savedRoutes = savedRoutes.filterNot { it.id == id }
        favEta.remove(id)
        favPlain.remove(id)
        favNone.remove(id)
        UiPrefs.setRouteFavorites(ctx, routeFav)
        UiPrefs.setSavedRoutes(ctx, savedRoutes)
    }

    fun openRecentRoute(fav: FavRoute) {
        val focus = if (fav.line.isNotBlank()) {
            RouteFocus.Mtr(fav.line, fav.title, fav.side.ifBlank { "up" }, fav.stopId)
        } else {
            RouteFocus.Bus(fav.asRoute(), fav.stopId)
        }
        openDetail(focus)
    }

    fun removeRecentRoute(id: String) {
        val ctx = app ?: return
        recentRoutes = recentRoutes.filterNot { it.id == id }
        UiPrefs.setRecentRoutes(ctx, recentRoutes)
    }

    fun clearRecentRoutes() {
        val ctx = app ?: return
        recentRoutes = emptyList()
        recent = emptyList()
        UiPrefs.setRecentRoutes(ctx, emptyList())
        persist()
    }

    private fun rememberStopFav(focus: RouteFocus, stop: DetailStop): FavRoute {
        return when (focus) {
            is RouteFocus.Bus -> FavRoute(
                id = focus.stopFavId(stop.id),
                title = focus.route.route,
                dest = focus.route.dest,
                stopName = stop.name,
                co = focus.route.co,
                route = focus.route.route,
                dir = focus.route.dir,
                serviceType = focus.route.serviceType,
                routeId = focus.route.routeId,
                region = focus.route.region,
                stopId = stop.id,
            )
            is RouteFocus.Mtr -> FavRoute(
                id = focus.stopFavId(stop.id),
                title = focus.name,
                dest = "",
                stopName = stop.name,
                stopId = stop.id,
                line = focus.code,
                side = focus.side,
            )
        }
    }

    fun toggleRouteFav() {
        val nearest = detailStops.minByOrNull { stop ->
            if (stop.lat == 0.0 || lat == 0.0) Double.MAX_VALUE
            else haversineMeters(lat, lng, stop.lat, stop.lng)
        } ?: detailStops.firstOrNull() ?: return
        toggleStopFav(nearest)
    }

    private fun rememberFav(focus: RouteFocus): FavRoute {
        val nearest = detailStops.minByOrNull { stop ->
            if (stop.lat == 0.0 || lat == 0.0) Double.MAX_VALUE
            else haversineMeters(lat, lng, stop.lat, stop.lng)
        }
        return when (focus) {
            is RouteFocus.Bus -> FavRoute(
                id = focus.favId,
                title = focus.route.route,
                dest = focus.route.dest,
                stopName = nearest?.name ?: focus.route.stopId,
                co = focus.route.co,
                route = focus.route.route,
                dir = focus.route.dir,
                serviceType = focus.route.serviceType,
                routeId = focus.route.routeId,
                region = focus.route.region,
                stopId = nearest?.id ?: focus.route.stopId,
            )
            is RouteFocus.Mtr -> {
                val station = index?.onLine(focus.code)?.minByOrNull { item ->
                    if (lat == 0.0) Double.MAX_VALUE else haversineMeters(lat, lng, item.lat, item.lng)
                }
                FavRoute(
                    id = focus.favId,
                    title = focus.name,
                    dest = "",
                    stopName = station?.name ?: nearest?.name.orEmpty(),
                    stopId = station?.sta ?: nearest?.id.orEmpty(),
                    line = focus.code,
                    side = focus.side,
                )
            }
        }
    }

    private fun refreshFavEtas(manual: Boolean = false) {
        val rows = savedRoutes
        if (rows.isEmpty()) {
            if (manual) refreshing = false
            return
        }
        favJob?.cancel()
        favJob = scope.launch {
            try {
                if (rows.any { it.line.isNotBlank() && !isMainlandMetroCode(it.line) } && index == null) {
                    ensureMtrIndex()
                }
                val hasMainlandMetroFav = rows.any { isMainlandMetroCode(it.line) }
                if (hasMainlandMetroFav) {
                    ensureMainlandMetro()
                    if (rows.any { it.line.startsWith("SZM:", ignoreCase = true) }) {
                        MainlandMetroSchedule.ensureLoaded(TransitRegion.SZ)
                    }
                    if (rows.any { it.line.startsWith("GZM:", ignoreCase = true) }) {
                        MainlandMetroSchedule.ensureLoaded(TransitRegion.GZ)
                    }
                }
                val idx = index
                val mm = mainlandMetro
                val gate = Semaphore(8)
                coroutineScope {
                    rows.forEach { row ->
                        launch(Dispatchers.IO) {
                            gate.withPermit {
                                val slots = try {
                                    if (isMainlandMetroCode(row.line) && row.stopId.isNotBlank() && mm != null) {
                                        val reg = if (row.line.startsWith("SZM:", ignoreCase = true)) TransitRegion.SZ else TransitRegion.GZ
                                        val rawStations = mm.onLine(row.line)
                                        val ordered = if (row.side == "down") rawStations.reversed() else rawStations
                                        val stIdx = ordered.indexOfFirst { it.sta == row.stopId }
                                        val stName = mm.station(row.stopId)?.name ?: row.stopName
                                        val destName = ordered.lastOrNull()?.name.orEmpty().ifBlank { row.dest }
                                        if (stIdx >= 0 && stIdx == ordered.lastIndex) {
                                            listOf(EtaSlot(null, false))
                                        } else {
                                            MainlandMetroSchedule.scheduledSlots(
                                                reg,
                                                row.line,
                                                row.title.ifBlank { mm.lineName(row.line) },
                                                stName,
                                                destName,
                                                stIdx.coerceAtLeast(0),
                                            )
                                        }
                                    } else if (row.line.isNotBlank() && row.stopId.isNotBlank() && idx != null) {
                                        val pair = api.mtr(row.line, row.stopId, idx::name)
                                        val trains = if (row.side == "down") pair.second else pair.first
                                        trains.map { EtaSlot(it.minutes, it.scheduled) }
                                    } else if (row.co == "LRT" && row.route.isNotBlank() && row.stopId.isNotBlank()) {
                                        lrtEta(row.stopId, row.route, row.dest)
                                    } else if (row.route.isNotBlank() && row.stopId.isNotBlank()) {
                                        api.live(row.asRoute())
                                    } else {
                                        null
                                    }
                                } catch (_: Exception) {
                                    null
                                }
                                if (slots != null) {
                                    withContext(Dispatchers.Main) {
                                        favPlain[row.id] = slots
                                        favEta[row.id] = slots
                                        val none = slots.none { it.minutes != null }
                                        if ((favNone[row.id] == true) != none) {
                                            favNone[row.id] = none
                                            favOrder++
                                        }
                                        markUpdated()
                                    }
                                }
                            }
                        }
                    }
                }
            } finally {
                if (manual) refreshing = false
            }
        }
    }

    private suspend fun loadDetailGeometry(
        token: Int,
        co: String,
        route: String,
        dir: String,
        serviceType: String,
        routeId: String,
        side: String,
        stops: List<DetailStop>,
    ) {
        val along = stops.map { AlongStop(co, it.id, it.name, it.lat, it.lng, it.seq) }
        val geo = try {
            api.routeGeometry(co, route, dir, serviceType, routeId, side, along)
        } catch (_: Exception) {
            null
        }
        withContext(Dispatchers.Main) {
            if (token != detailToken) return@withContext
            detailPathPoints = geo?.points.orEmpty()
        }
    }

    private suspend fun loadBusDetail(route: Route, token: Int) {
        if (route.co == "LRT") {
            loadLrtDetail(route, token)
            return
        }
        val stops = try {
            api.routeStops(route)
        } catch (_: Exception) {
            emptyList()
        }
        if (token != detailToken) return
        val ordered = stops.inStopOrder { it.seq }
        detailStops = ordered.map { DetailStop(it.id, it.name, it.lat, it.lng, it.seq) }
        detailPathPoints = emptyList()
        detailFares.clear()
        detailFares.putAll(resolveStopFares(ordered, emptyMap()))
        detailReady = true

        if (isMainlandBusCo(route.co)) {
            val targetStop = detailStops.firstOrNull { it.id == route.stopId }
                ?: nearestStop(detailStops, lat, lng)
                ?: detailStops.firstOrNull()
            val targetOrder = targetStop?.seq ?: route.serviceType.toIntOrNull() ?: 1
            coroutineScope {
                launch(Dispatchers.IO) {
                    loadDetailGeometry(token, route.co, route.route, route.dir, route.serviceType, route.routeId, "", detailStops)
                }
                launch(Dispatchers.IO) {
                    val batch = try {
                        MainlandBusClient.routeStopEtas(route, targetOrder = targetOrder, force = false)
                    } catch (_: Exception) {
                        emptyMap()
                    }
                    withContext(Dispatchers.Main) {
                        if (token != detailToken) return@withContext
                        detailStops.forEach { stop ->
                            publishDetailEta(token, stop.id, batch[stop.id] ?: listOf(EtaSlot(null, false)))
                        }
                    }
                }
                if (targetStop != null) {
                    launch(Dispatchers.IO) {
                        val exact = try {
                            MainlandBusClient.live(
                                route.copy(stopId = targetStop.id, serviceType = targetStop.seq.toString()),
                                force = false,
                            )
                        } catch (_: Exception) {
                            null
                        }
                        if (exact != null && exact.any { it.minutes != null }) {
                            withContext(Dispatchers.Main) { publishDetailEta(token, targetStop.id, exact) }
                        }
                    }
                }
            }
            return
        }

        val gate = Semaphore(8)
        coroutineScope {
            launch(Dispatchers.IO) {
                loadDetailGeometry(token, route.co, route.route, route.dir, route.serviceType, route.routeId, "", detailStops)
            }
            launch(Dispatchers.IO) {
                val bySeq = try {
                    api.fares(route)
                } catch (_: Exception) {
                    emptyMap()
                }
                if (token != detailToken || bySeq.isEmpty()) return@launch
                val resolved = resolveStopFares(ordered, bySeq)
                withContext(Dispatchers.Main) {
                    if (token != detailToken) return@withContext
                    detailFares.clear()
                    detailFares.putAll(resolved)
                }
            }
            val prioritized = if (route.stopId.isNotBlank()) {
                val focusIdx = detailStops.indexOfFirst { it.id == route.stopId }
                if (focusIdx >= 0) {
                    detailStops.indices.sortedBy { kotlin.math.abs(it - focusIdx) }.map { detailStops[it] }
                } else {
                    detailStops
                }
            } else {
                detailStops
            }
            prioritized.forEach { stop ->
                launch(Dispatchers.IO) {
                    gate.withPermit {
                        if (token != detailToken) return@withPermit
                        val slots = try {
                            api.live(route.copy(stopId = stop.id))
                        } catch (_: Exception) {
                            null
                        }
                        withContext(Dispatchers.Main) { publishDetailEta(token, stop.id, slots) }
                    }
                }
            }
        }
    }

    private suspend fun loadMtrDetail(focus: RouteFocus.Mtr, token: Int) {
        if (isMainlandMetroCode(focus.code)) {
            ensureMainlandMetro()
            val reg = if (focus.code.startsWith("SZM:", ignoreCase = true)) TransitRegion.SZ else TransitRegion.GZ
            MainlandMetroSchedule.ensureLoaded(reg)
            if (token != detailToken) return
            val rawStations = mainlandMetro?.onLine(focus.code).orEmpty()
            val orderedStations = if (focus.side == "down") rawStations.reversed() else rawStations
            val destName = orderedStations.lastOrNull()?.name.orEmpty()
            detailStops = orderedStations.mapIndexed { i, station ->
                DetailStop(station.sta, station.name, station.lat, station.lng, i + 1)
            }
            detailPathPoints = emptyList()
            detailFares.clear()
            detailReady = true
            detailStops.forEachIndexed { idx, stop ->
                val slots = if (idx == detailStops.lastIndex) {
                    listOf(EtaSlot(null, false))
                } else {
                    MainlandMetroSchedule.scheduledSlots(reg, focus.code, focus.name, stop.name, destName, idx)
                }
                publishDetailEta(token, stop.id, slots)
            }
            return
        }
        ensureMtrIndex()
        val idx = index ?: return
        if (token != detailToken) return
        val stations = idx.onLine(focus.code)
        detailStops = stations.mapIndexed { i, station ->
            DetailStop(station.sta, station.name, station.lat, station.lng, i + 1)
        }.inStopOrder { it.seq }
        detailPathPoints = emptyList()
        detailFares.clear()
        detailReady = true
        val gate = Semaphore(8)
        coroutineScope {
            launch(Dispatchers.IO) {
                loadDetailGeometry(token, "MTR", focus.code, focus.side, "1", "", focus.side, detailStops)
            }
            detailStops.forEach { stop ->
                launch(Dispatchers.IO) {
                    gate.withPermit {
                        if (token != detailToken) return@withPermit
                        val pair = try {
                            api.mtr(focus.code, stop.id, idx::name)
                        } catch (_: Exception) {
                            null
                        }
                        val trains = if (pair == null) {
                            null
                        } else if (focus.side == "down") {
                            pair.second
                        } else {
                            pair.first
                        }
                        val slots = trains?.map { EtaSlot(it.minutes, it.scheduled) }
                        withContext(Dispatchers.Main) { publishDetailEta(token, stop.id, slots) }
                    }
                }
            }
        }
    }

    private fun publishDetailEta(token: Int, id: String, slots: List<EtaSlot>?) {
        if (token != detailToken || slots == null) return
        val ready = slots
        val timed = ready.filter { it.minutes != null }.take(3)
        detailNext[id] = timed.firstOrNull() ?: ready.firstOrNull()
        detailTimes[id] = if (timed.isEmpty()) listOf(EtaSlot(null, ready.any { it.scheduled })) else timed
    }

    fun open(key: String) {
        openKey = key
        val stop = stops.firstOrNull { it.key == key } ?: return
        pushRecent(stop.toSaved())
        scope.launch { refreshVisibleEtas() }
        persist()
    }

    fun openStop(stop: Stop) {
        // Keep the query and results so back returns to the search results.
        if (stop.co == "LRT") {
            pushRecent(stop.toSaved())
            persist()
            openRailStationFromSearch("LRT", stop.id)
            return
        }
        val existing = stops.indexOfFirst { it.key == stop.key }
        stops = if (existing >= 0) {
            stops.map { if (it.key == stop.key) stop.copy(routes = stop.routes.ifEmpty { it.routes }, meters = it.meters) else it }
        } else {
            listOf(stop) + stops
        }
        openKey = stop.key
        pushRecent(stop.toSaved())
        persist()
        stopPage = stops.firstOrNull { it.key == stop.key } ?: stop
        scope.launch { refreshVisibleEtas() }
        if (stop.routes.isEmpty() || stop.lat == 0.0) {
            scope.launch {
                val full = try {
                    withContext(Dispatchers.IO) { api.routesAt(lat, lng, stop.id, stop.co) }
                } catch (_: Exception) {
                    null
                }
                if (full != null) {
                    stops = stops.map { current ->
                        if (current.key != stop.key) current
                        else current.copy(
                            name = full.name.ifBlank { current.name },
                            lat = if (full.lat != 0.0) full.lat else current.lat,
                            lng = if (full.lng != 0.0) full.lng else current.lng,
                            routes = full.routes.ifEmpty { current.routes },
                        )
                    }
                    refreshVisibleEtas()
                }
            }
        }
    }

    fun closeStopPage() {
        stopPage = null
    }

    // The stop as currently held in the nearby list, so live ETA updates show on the stop page.
    val stopPageStop: Stop?
        get() {
            val page = stopPage ?: return null
            return stops.firstOrNull { it.key == page.key } ?: page
        }

    fun openMtr(station: MtrStop) {
        tab = Tab.Mtr
        if (mtr.none { it.sta == station.sta }) mtr = listOf(station) + mtr
        scope.launch { refreshMtr() }
    }

    fun toggleFav(stop: Stop) {
        fav = if (fav.any { it.key == stop.key }) {
            fav.filterNot { it.key == stop.key }
        } else {
            listOf(stop.toSaved()) + fav
        }
        persist()
    }

    fun chooseSearch(mode: SearchMode) {
        if (searchMode == mode) return
        searchMode = mode
        along = emptyList()
        if (query.isBlank()) {
            foundStops = emptyList()
            foundRoutes = emptyList()
            foundMtr = emptyList()
            return
        }
        val cached = lastSearch
        if (!searchFailed && cached != null) publishSearch(cached, query)
        else publishSearch(localBundle(query), query)
    }

    fun retrySearch() {
        val value = query
        if (value.isBlank()) return
        onQuery(value)
    }

    fun onQuery(value: String) {
        query = value
        searchJob?.cancel()
        along = emptyList()
        if (value.isBlank()) {
            lastSearch = null
            foundStops = emptyList()
            foundRoutes = emptyList()
            foundMtr = emptyList()
            searching = false
            searchFailed = false
            return
        }
        searching = true
        searchFailed = false
        publishSearch(localBundle(value), value)
        searchJob = scope.launch {
            delay(160)
            val region = detectTransitRegion(lat, lng)
            if (region == TransitRegion.SZ || region == TransitRegion.GZ) ensureMainlandMetro()
            val bundle = try {
                api.search(value, lat, lng)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (query != value) return@launch
                searching = false
                publishSearch(localBundle(value), value)
                searchFailed = true
                return@launch
            }
            if (query != value) return@launch
            searching = false
            searchFailed = false
            rememberRoutes(bundle.routes)
            val idx = index
            val extraMetro = if (region == TransitRegion.SZ || region == TransitRegion.GZ) {
                mainlandMetro?.search(region, value).orEmpty()
            } else {
                emptyList()
            }
            val placed = bundle.copy(
                mtr = (extraMetro + bundle.mtr.map { station ->
                    val geo = idx?.stations?.firstOrNull { it.sta == station.sta }
                    if (geo == null) station else station.copy(lat = geo.lat, lng = geo.lng, nameEn = station.nameEn)
                }).distinctBy { it.sta },
            )
            lastSearch = placed
            publishSearch(placed, value)
        }
    }

    private fun rememberRoutes(routes: List<Route>) {
        if (routes.isEmpty()) return
        remembered = mergeRouteMemory(remembered, routes)
        val ctx = app ?: return
        val snapshot = remembered
        try {
            writer.execute { RouteMemory.write(ctx, snapshot) }
        } catch (_: Exception) {
        }
    }

    private fun localBundle(raw: String): SearchBundle {
        val known = mergeRouteMemory(remembered, stops.flatMap { it.routes } + savedRoutes.map { it.asRoute() })
        val stations = index?.stations.orEmpty().mapNotNull { station ->
            if (!matchesStopName(raw, station.name, station.nameEn)) return@mapNotNull null
            MtrStop(
                sta = station.sta,
                name = station.name,
                meters = 0,
                lat = station.lat,
                lng = station.lng,
                lines = station.lines.zip(station.lineNames).map { (code, label) ->
                    MtrLine(code, label, emptyList(), emptyList())
                },
                nameEn = station.nameEn,
            )
        }
        val region = detectTransitRegion(lat, lng)
        val mainlandStations = if (region == TransitRegion.SZ || region == TransitRegion.GZ) {
            mainlandMetro?.search(region, raw).orEmpty()
        } else {
            emptyList()
        }
        return SearchBundle(
            stops = stops.filter { matchesStopName(raw, it.name, it.nameEn) },
            routes = known,
            mtr = (mainlandStations + mtr.filter { matchesStopName(raw, it.name, it.nameEn) } + stations).distinctBy { it.sta },
        )
    }

    private fun publishSearch(bundle: SearchBundle, raw: String) {
        when (searchMode) {
            SearchMode.Route -> {
                foundStops = emptyList()
                foundMtr = emptyList()
                foundRoutes = dedupeRouteHits(
                    (bundle.routes + (light?.searchRoutes(raw).orEmpty())).mapNotNull { route ->
                        routeSearchRank(raw, route.route, route.dest)?.let { rank -> rank to route }
                    }.sortedWith(compareBy({ it.first }, { it.second.route.length }, { it.second.route }))
                        .map { it.second },
                )
            }
            SearchMode.StopName -> {
                foundRoutes = emptyList()
                foundStops = bundle.stops.filter { matchesStopName(raw, it.name, it.nameEn) } +
                    (light?.searchStops(raw).orEmpty())
                foundMtr = bundle.mtr.filter { matchesStopName(raw, it.name, it.nameEn) }
            }
        }
    }

    fun openRoute(route: Route) {
        showSettings = false
        showMap = false
        openDetail(RouteFocus.Bus(route))
    }

    private fun reconcileTermini() {
        val routesWithBoarding = HashSet<String>()
        stops.forEach { stop ->
            stop.routes.forEach { route ->
                if (!isAlightingOnlyStop(stop.name, route.dest)) {
                    routesWithBoarding.add(routeIdentityKey(route.co, route.route, route.serviceType, route.routeId))
                }
            }
        }
        stops.forEach { stop ->
            stop.routes.forEach { route ->
                if (shownBound.containsKey(route.key)) return@forEach
                if (!isAlightingOnlyStop(stop.name, route.dest)) return@forEach
                val ridKey = routeIdentityKey(route.co, route.route, route.serviceType, route.routeId)
                if (ridKey in routesWithBoarding) return@forEach
                val local = otherBound(bounds, route)
                if (local != null) {
                    if (!isAlightingOnlyStop(local.stopName, local.dest)) {
                        adoptBound(route.key, local, flipGen[route.key] ?: 0)
                    }
                    return@forEach
                }
                val generation = flipGen[route.key] ?: 0
                scope.launch {
                    val remote = try {
                        api.otherBound(route, lat, lng)
                    } catch (_: Exception) {
                        null
                    } ?: return@launch
                    if (shownBound.containsKey(route.key)) return@launch
                    if (isAlightingOnlyStop(remote.stopName, remote.dest)) return@launch
                    adoptBound(route.key, remote, generation)
                }
            }
        }
    }

    fun focusNav(which: String) {
        planPick = which
        val chosen = if (which == "d") dest else origin
        val text = if (which == "d") destText else originText
        if (chosen != null || text.isBlank()) {
            navHits = emptyList()
            return
        }
        searchNav(which, text)
    }

    fun editNav(which: String, text: String) {
        planPick = which
        if (which == "d") {
            destText = text
            dest = null
        } else {
            originText = text
            origin = null
        }
        plan = null
        planFailed = false
        planUnavailable = false
        if (text.isBlank()) {
            navHits = emptyList()
            placeJob?.cancel()
            return
        }
        searchNav(which, text)
    }

    fun pickNav(hit: NavHit) {
        val place = Place(hit.name, hit.lat, hit.lng)
        if (planPick == "d") {
            dest = place
            destText = hit.name
        } else {
            origin = place
            originText = hit.name
        }
        navHits = emptyList()
        plan = null
        planFailed = false
        planUnavailable = false
        persist()
    }

    fun swapNav() {
        val prevOrigin = origin
        val prevOriginText = originText
        origin = dest
        originText = destText
        dest = prevOrigin
        destText = prevOriginText
        navHits = emptyList()
        plan = null
        planFailed = false
        planUnavailable = false
        persist()
    }

    fun useHereNav(which: String, label: String) {
        if (lat == 0.0 || lng == 0.0) return
        val here = Place(label, lat, lng)
        if (which == "d") {
            dest = here
            destText = label
        } else {
            origin = here
            originText = label
        }
        navHits = emptyList()
        plan = null
        planFailed = false
        planUnavailable = false
        persist()
    }

    fun confirmNav() {
        if (origin == null || dest == null) return
        navHits = emptyList()
        planMode = "transit"
        runPlan()
    }

    private fun searchNav(which: String, text: String) {
        placeJob?.cancel()
        placeJob = scope.launch {
            delay(160)
            val hits = try {
                api.search(text, lat, lng)
            } catch (_: Exception) {
                SearchBundle(emptyList(), emptyList(), emptyList())
            }
            val current = if (which == "d") destText else originText
            if (planPick != which || current != text) return@launch
            if ((if (which == "d") dest else origin) != null) return@launch
            navHits = stationHits(text, hits.stops + (light?.searchStops(text).orEmpty()), hits.mtr) { sta ->
                index?.stations?.firstOrNull { it.sta == sta }?.let { it.lat to it.lng }
            }
        }
    }

    fun runPlan() {
        val from = origin ?: return
        val to = dest ?: return
        planFailed = false
        planUnavailable = false
        plan = null
        planning = true
        planJob?.cancel()
        planJob = scope.launch {
            try {
                val result = try {
                    api.computeRoute(from, to, planMode)
                } catch (_: Exception) {
                    planFailed = true
                    null
                }
                val usable = result != null && !result.mock && (result.rides.isNotEmpty() || result.walkMinutes > 0)
                if (usable && result != null) {
                    plan = priced(result)
                    planFailed = false
                    planUnavailable = false
                    persist()
                } else if (!planFailed) {
                    plan = null
                    planUnavailable = true
                }
            } finally {
                planning = false
            }
        }
    }

    private suspend fun priced(plan: TripPlan): TripPlan {
        val ctx = app ?: return plan
        coroutineScope {
            if (index == null) launch { ensureMtrIndex() }
            if (light == null) launch { ensureLightIndex() }
        }
        val book = atlas ?: withContext(Dispatchers.IO) { RailAtlas.load(ctx) }.also { loaded ->
            if (atlas == null) atlas = loaded
        }
        val heavyStops = index?.stations?.map { NamedStop(it.sta, it.name, it.nameEn) }.orEmpty()
        val lightStops = light?.stops?.map { NamedStop(it.id, it.name, it.nameEn) }.orEmpty()
        return plan.copy(fare = tripFare(plan.rides.map { book.ridePrice(it, heavyStops, lightStops) }))
    }

    fun locateGranted() {
        pullLocation(force = true)
    }

    fun permitted(context: Context): Boolean {
        val fine = context.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = context.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    fun close() {
        foreground = false
        autoRefreshJob?.cancel()
        nearbyJob?.cancel()
        etaJob?.cancel()
        mtrJob?.cancel()
        favJob?.cancel()
        detailJob?.cancel()
        detailRefreshJob?.cancel()
        searchJob?.cancel()
        placeJob?.cancel()
        planJob?.cancel()
        persistJob?.cancel()
        stopLocationUpdates()
        writer.shutdownNow()
    }

    private fun stopLocationUpdates() {
        locationJob?.cancel()
        locationJob = null
        val ctx = app ?: return
        val previous = fixListener ?: return
        fixListener = null
        try {
            ctx.getSystemService(LocationManager::class.java)?.removeUpdates(previous)
        } catch (_: Exception) {
        }
    }

    fun flush() {
        persistDirty = false
        persistJob?.cancel()
        val ctx = app ?: return
        val snap = capture()
        val saved = savedRoutes
        // Never block the main thread waiting on disk; SnapshotStore.write already uses atomic rename.
        try {
            writer.execute { SnapshotStore.write(ctx, snap, saved) }
        } catch (_: Exception) {
            persist()
        }
    }

    private suspend fun lrtEta(stopId: String, routeNo: String, dest: String): List<EtaSlot>? {
        val calls = api.lrt(stopId) ?: return null
        val matched = calls.filter { it.route == routeNo && (dest.isBlank() || lrtDestMatch(it.dest, dest)) }
        val picked = matched.ifEmpty { calls.filter { it.route == routeNo } }
        val times = picked.mapNotNull { it.minutes }
        return if (times.isEmpty()) listOf(EtaSlot(null, false)) else times.take(3).map { EtaSlot(it, false) }
    }

    private suspend fun refreshLrt() {
        if (detectTransitRegion(lat, lng) != TransitRegion.HK) {
            lrt = emptyList()
            return
        }
        val idx = light ?: return
        if (lat == 0.0 || lng == 0.0) return
        val nearby = idx.near(lat, lng)
        if (nearby.isEmpty()) {
            lrt = emptyList()
            return
        }
        val existingById = lrt.associateBy { it.id }
        val built = nearby.map { (stop, meters) ->
            existingById[stop.id]?.copy(meters = meters) ?: lrtStop(stop, meters, null)
        }
        lrt = built
        coroutineScope {
            nearby.forEach { (stop, _) -> launch { refreshLrtStop(stop.id) } }
        }
    }

    private suspend fun refreshLrtLive() {
        val current = lrt
        if (current.isEmpty()) {
            refreshLrt()
            return
        }
        coroutineScope {
            current.forEach { stop -> launch { refreshLrtStop(stop.id) } }
        }
    }

    private suspend fun refreshLrtStop(stopId: String) {
        val idx = light ?: return
        val stop = idx.byId(stopId) ?: return
        val meters = if (lat != 0.0 && stop.lat != 0.0) haversineMeters(lat, lng, stop.lat, stop.lng).toInt() else 0
        val calls = try {
            api.lrt(stopId)
        } catch (_: Exception) {
            null
        }
        if (calls == null) return
        val row = lrtStop(stop, meters, calls)
        lrt = if (lrt.any { it.id == stopId }) lrt.map { if (it.id == stopId) row else it } else listOf(row) + lrt
        markUpdated()
    }

    private fun lrtStop(stop: LightRailIndex.Stop, meters: Int, calls: List<TransitApi.LrtCall>?): Stop {
        val catalogue = stop.routes.groupBy { it.route }
        val liveRoutes = calls.orEmpty().map { it.route }.distinct()
        val numbers = (catalogue.keys + liveRoutes).distinct()
        val routes = numbers.mapNotNull { number ->
            val visits = catalogue[number].orEmpty()
            val live = calls?.filter { it.route == number }.orEmpty()
            val dirs = visits.map { it.dir }.distinct()
            var preferred = visits.minByOrNull { visit ->
                val times = live.filter {
                    lrtDestMatch(it.destTc, visit.destTc) || lrtDestMatch(it.destEn, visit.destEn) || lrtDestMatch(it.dest, visit.dest())
                }.mapNotNull { it.minutes }
                times.minOrNull() ?: Int.MAX_VALUE
            } ?: visits.firstOrNull()
            if (preferred != null && (atDestinationTerminus(stop.nameTc, preferred.destTc) || atDestinationTerminus(stop.name, preferred.dest()))) {
                val away = visits.firstOrNull {
                    it.dir != preferred!!.dir &&
                        !atDestinationTerminus(stop.nameTc, it.destTc) &&
                        !atDestinationTerminus(stop.name, it.dest())
                }
                if (away != null) preferred = away
            }
            val dest = preferred?.dest() ?: live.firstOrNull()?.dest.orEmpty()
            val matchTc = preferred?.destTc.orEmpty()
            val matchEn = preferred?.destEn.orEmpty()
            val dir = preferred?.dir ?: "S"
            val route = Route(
                co = "LRT",
                route = number,
                dir = dir,
                serviceType = "1",
                dest = dest,
                stopId = stop.id,
                routeId = "",
                region = "",
                state = if (calls == null) EtaState.Loading else EtaState.Ready,
                etas = if (calls == null) {
                    emptyList()
                } else {
                    val directed = live.filter {
                        dest.isBlank() ||
                            lrtDestMatch(it.dest, dest) ||
                            (matchTc.isNotBlank() && lrtDestMatch(it.destTc, matchTc)) ||
                            (matchEn.isNotBlank() && lrtDestMatch(it.destEn, matchEn))
                    }
                    val times = (directed.ifEmpty { live }).mapNotNull { it.minutes }
                    if (times.isEmpty()) listOf(EtaSlot(null, false)) else times.take(3).map { EtaSlot(it, false) }
                },
            )
            val other = visits.firstOrNull { it.dir != dir }
            if (other != null) {
                lrtOpposite[route.key] = BoundHit(
                    co = "LRT",
                    route = number,
                    dir = other.dir,
                    serviceType = "1",
                    dest = other.dest(),
                    stopId = stop.id,
                    stopName = stop.name,
                    routeId = "",
                    region = "",
                    meters = meters,
                    lat = stop.lat,
                    lng = stop.lng,
                )
            } else if (dirs.size < 2 && live.map { it.dest }.distinct().size > 1) {
                val alt = live.firstOrNull { !lrtDestMatch(it.dest, dest) }?.dest
                if (!alt.isNullOrBlank()) {
                    lrtOpposite[route.key] = BoundHit(
                        co = "LRT",
                        route = number,
                        dir = "S",
                        serviceType = "1",
                        dest = alt,
                        stopId = stop.id,
                        stopName = stop.name,
                        routeId = "",
                        region = "",
                        meters = meters,
                        lat = stop.lat,
                        lng = stop.lng,
                    )
                }
            }
            if (calls != null) {
                etaPlain[route.key] = route.etas
                statePlain[route.key] = route.state
                etaState[route.key] = route.state
                etaSlots[route.key] = route.etas
            }
            route
        }
        return Stop(
            key = "LRT|${stop.id}",
            co = "LRT",
            id = stop.id,
            name = stop.name,
            meters = meters,
            lat = stop.lat,
            lng = stop.lng,
            routes = routes,
            nameEn = stop.nameEn,
        )
    }

    private suspend fun loadLrtDetail(route: Route, token: Int) {
        ensureLightIndex()
        val idx = light ?: return
        val along = idx.stopsOn(route.route, route.dir)
        val stops = if (along.isNotEmpty()) {
            along.map { DetailStop(it.stop.id, it.stop.name, it.stop.lat, it.stop.lng, it.seq) }
        } else {
            val only = idx.byId(route.stopId)
            if (only == null) emptyList() else listOf(DetailStop(only.id, only.name, only.lat, only.lng, 1))
        }
        if (token != detailToken) return
        detailStops = stops
        detailFares.clear()
        detailReady = true
        detailPathPoints = emptyList()
        val gate = Semaphore(8)
        coroutineScope {
            launch(Dispatchers.IO) {
                loadDetailGeometry(token, "LRT", route.route, route.dir, route.serviceType, route.routeId, "", detailStops)
            }
            detailStops.forEach { stop ->
                launch(Dispatchers.IO) {
                    gate.withPermit {
                        if (token != detailToken) return@withPermit
                        val slots = try {
                            lrtEta(stop.id, route.route, route.dest)
                        } catch (_: Exception) {
                            null
                        }
                        withContext(Dispatchers.Main) { publishDetailEta(token, stop.id, slots) }
                    }
                }
            }
        }
    }

    private fun refreshNearby(manual: Boolean = false) {
        nearbyJob?.cancel()
        nearbyJob = scope.launch {
            try {
            launch { refreshLrt() }
            val page = try {
                api.nearby(lat, lng, radius)
            } catch (_: Exception) {
                if (stops.isEmpty()) failed = true
                return@launch
            }
            val next = page.stops
            bounds = page.bounds
            failed = false
            val previous = stops.flatMap { it.routes }.associateBy { it.key }
            val merged = next.map { stop ->
                val old = stops.firstOrNull { it.key == stop.key }
                stop.copy(
                    lat = old?.lat ?: stop.lat,
                    lng = old?.lng ?: stop.lng,
                    routes = stop.routes.map { route ->
                        val prior = previous[route.key]
                        if (route.state == EtaState.Ready) {
                            route
                        } else if (prior != null && prior.state == EtaState.Ready) {
                            route.copy(state = prior.state, etas = prior.etas)
                        } else {
                            route
                        }
                    },
                )
            }
            stops = merged
            merged.forEach { stop ->
                stop.routes.forEach { route ->
                    if (route.state == EtaState.Ready) {
                        etaPlain[route.key] = route.etas
                        statePlain[route.key] = EtaState.Ready
                        etaState[route.key] = EtaState.Ready
                        etaSlots[route.key] = route.etas
                    }
                }
            }
            if (stops.none { it.key == openKey }) openKey = stops.firstOrNull()?.key.orEmpty()
            enrichCoords()
            refreshVisibleEtas()
            // Keep the pull-to-refresh spinner until visible ETA requests finish, not just the nearby list.
            if (manual) etaJob?.join()
            reconcileTermini()
            index?.let { applyMtr(it) }
            refreshMtr()
            persist()
            } finally {
                if (manual) refreshing = false
            }
        }
    }

    private fun refreshVisibleEtas() {
        // Prioritize nearest / expanded stops first so the visible viewport populates earliest.
        val orderedStops = stops.sortedWith(compareBy<Stop>({ it.key != openKey }, { it.meters }))
        val pairs = orderedStops.flatMap { stop -> stop.routes.map { stop.key to it } }
        etaJob?.cancel()
        etaJob = scope.launch {
            val gate = Semaphore(8)
            pairs.forEach { (stopKey, route) ->
                launch(Dispatchers.IO) {
                    gate.withPermit {
                        var slots: List<EtaSlot>? = null
                        var attempt = 0
                        while (attempt < 2 && slots == null) {
                            attempt += 1
                            slots = try {
                                api.live(route)
                            } catch (_: Exception) {
                                null
                            }
                        }
                        withContext(Dispatchers.Main) {
                            applyEta(stopKey, route.key, slots)
                        }
                    }
                }
            }
        }
    }

    private fun applyEta(stopKey: String, routeKey: String, slots: List<EtaSlot>?) {
        val route = stops.firstOrNull { it.key == stopKey }?.routes?.firstOrNull { it.key == routeKey } ?: return
        val prior = statePlain[routeKey] ?: route.state
        if (slots == null) {
            if (prior != EtaState.Ready) {
                statePlain[routeKey] = EtaState.Failed
                etaState[routeKey] = EtaState.Failed
            }
            return
        }
        statePlain[routeKey] = EtaState.Ready
        etaPlain[routeKey] = slots
        etaState[routeKey] = EtaState.Ready
        etaSlots[routeKey] = slots
        val none = slots.none { it.minutes != null }
        if ((nonePlain[routeKey] == true) != none) {
            nonePlain[routeKey] = none
            etaOrder++
        }
        markUpdated()
        if (!loggedEta) {
            loggedEta = true
            Log.i(TAG, "eta ${SystemClock.elapsedRealtime() - bootAt}ms")
        }
        persist()
    }

    private suspend fun refreshMtr() {
        val region = detectTransitRegion(lat, lng)
        if (region == TransitRegion.SZ || region == TransitRegion.GZ) {
            ensureMainlandMetro()
            MainlandMetroSchedule.ensureLoaded(region)
            index?.let { applyMtr(it) } ?: applyMainlandMtr(region)
            val current = mtr
            if (current.isEmpty()) return
            val mm = mainlandMetro ?: return
            current.forEach { station ->
                station.lines.forEach { line ->
                    val sideId = "${station.sta}|${line.code}"
                    val termini = mm.termini(line.code)
                    val upDest = termini?.first.orEmpty()
                    val downDest = termini?.second.orEmpty()
                    val lineStops = mm.onLine(line.code)
                    val stIdx = lineStops.indexOfFirst { it.sta == station.sta }.coerceAtLeast(0)
                    val revIdx = (lineStops.lastIndex - stIdx).coerceAtLeast(0)
                    val upTrains = MainlandMetroSchedule.scheduledTrains(region, line.code, line.name, station.name, upDest, stIdx)
                    val downTrains = MainlandMetroSchedule.scheduledTrains(region, line.code, line.name, station.name, downDest, revIdx)
                    val board = TrainBoard(upTrains, downTrains)
                    mtrPlain[sideId] = board
                    mtrLive[sideId] = board
                    if (sideId !in mtrSide) {
                        val preferred = if (atDestinationTerminus(station.name, upDest) && downDest.isNotBlank()) "down" else "up"
                        mtrSide[sideId] = preferred
                        sidePlain[sideId] = preferred
                        mtrOrder++
                    }
                }
            }
            markUpdated()
            persist()
            return
        }
        val idx = index ?: return
        if (mtr.isEmpty()) applyMtr(idx)
        val current = mtr
        if (current.isEmpty()) return
        mtrJob?.cancel()
        val job = scope.launch {
            val gate = Semaphore(6)
            coroutineScope {
                current.forEach { station ->
                    station.lines.forEach { line ->
                        launch(Dispatchers.IO) {
                            gate.withPermit {
                                val pair = try {
                                    api.mtr(line.code, station.sta, idx::name)
                                } catch (_: Exception) {
                                    null
                                } ?: return@withPermit
                                withContext(Dispatchers.Main) {
                                    val sideId = "${station.sta}|${line.code}"
                                    val board = TrainBoard(pair.first, pair.second)
                                    mtrPlain[sideId] = board
                                    mtrLive[sideId] = board
                                    if (sideId !in mtrSide && (pair.first.isNotEmpty() || pair.second.isNotEmpty())) {
                                        val preferred = preferredMtrSide(pair.first, pair.second)
                                        var side = usefulMtrSide(line.code, station.sta, preferred)
                                        val arriving = if (side == "down") pair.second else pair.first
                                        val dest = arriving.firstOrNull()?.dest.orEmpty()
                                        if (atDestinationTerminus(station.name, dest)) {
                                            val flipped = if (side == "down") "up" else "down"
                                            val other = if (flipped == "down") pair.second else pair.first
                                            val otherDest = other.firstOrNull()?.dest.orEmpty()
                                            if (otherDest.isBlank() || !atDestinationTerminus(station.name, otherDest)) side = flipped
                                        }
                                        mtrSide[sideId] = side
                                        sidePlain[sideId] = side
                                        mtrOrder++
                                    }
                                    val side = mtrSide[sideId] ?: sidePlain[sideId]
                                    val shown = if (side == "down") pair.second else pair.first
                                    val waiting = pair.first.isEmpty() && pair.second.isEmpty()
                                    val none = !waiting && shown.none { it.minutes != null }
                                    if ((mtrNone[sideId] == true) != none) {
                                        mtrNone[sideId] = none
                                        mtrOrder++
                                    }
                                    markUpdated()
                                    if (!loggedEta) {
                                        loggedEta = true
                                        Log.i(TAG, "eta ${SystemClock.elapsedRealtime() - bootAt}ms")
                                    }
                                    persist()
                                }
                            }
                        }
                    }
                }
            }
        }
        mtrJob = job
        job.join()
    }

    private fun applyMainlandMtr(region: TransitRegion) {
        val mm = mainlandMetro ?: return
        mtr = mm.near(region, lat, lng)
    }

    private fun applyMtr(idx: MtrIndex) {
        val region = detectTransitRegion(lat, lng)
        if (region == TransitRegion.SZ || region == TransitRegion.GZ) {
            if (mainlandMetro != null) {
                applyMainlandMtr(region)
                return
            }
        }
        val previous = mtr.associateBy { it.sta }
        mtr = idx.near(lat, lng).map { station ->
            val old = previous[station.sta] ?: return@map station
            station.copy(
                lines = station.lines.map { line ->
                    val prior = old.lines.firstOrNull { it.code == line.code }
                    if (prior == null) line else line.copy(up = prior.up, down = prior.down)
                },
            )
        }
    }

    private fun enrichCoords() {
        val ctxLat = lat
        val ctxLng = lng
        stops.filter { it.lat == 0.0 }.take(8).forEach { stop ->
            scope.launch(Dispatchers.IO) {
                val full = try {
                    api.routesAt(ctxLat, ctxLng, stop.id, stop.co)
                } catch (_: Exception) {
                    null
                } ?: return@launch
                if (full.lat == 0.0) return@launch
                withContext(Dispatchers.Main) {
                    stops = stops.map { current ->
                        if (current.key != stop.key) current
                        else current.copy(lat = full.lat, lng = full.lng, name = current.name.ifBlank { full.name })
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun pullLocation(force: Boolean = false) {
        val ctx = app ?: return
        if (!permitted(ctx)) return
        locationJob?.cancel()
        val previous = fixListener
        fixListener = null
        locationJob = scope.launch {
            val lm = ctx.getSystemService(LocationManager::class.java) ?: return@launch
            val (fix, providers) = withContext(Dispatchers.IO) {
                if (previous != null) {
                    try {
                        lm.removeUpdates(previous)
                    } catch (_: Exception) {
                    }
                }
                val best = listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.PASSIVE_PROVIDER,
                ).mapNotNull { provider ->
                    try {
                        lm.getLastKnownLocation(provider)
                    } catch (_: SecurityException) {
                        null
                    }
                }.maxByOrNull { it.time }
                val active = listOf(
                    LocationManager.GPS_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                ).filter { provider ->
                    try {
                        lm.isProviderEnabled(provider)
                    } catch (_: Exception) {
                        false
                    }
                }
                best to active
            }
            if (fix != null) {
                val moved = haversineMeters(lat, lng, fix.latitude, fix.longitude)
                if (force || moved > 150) {
                    lat = fix.latitude
                    lng = fix.longitude
                    val reg = detectTransitRegion(lat, lng)
                    if (reg == TransitRegion.SZ || reg == TransitRegion.GZ) ensureMainlandMetro()
                    val idx = index
                    if (idx != null) applyMtr(idx) else if (reg != TransitRegion.HK) applyMainlandMtr(reg)
                    refreshNearby()
                }
            }
            if (providers.isEmpty()) return@launch
            val listener = object : LocationListener {
                override fun onLocationChanged(location: android.location.Location) {
                    if (fixListener !== this) return
                    fixListener = null
                    try {
                        lm.removeUpdates(this)
                    } catch (_: Exception) {
                    }
                    val moved = haversineMeters(lat, lng, location.latitude, location.longitude)
                    if (moved > 80) {
                        lat = location.latitude
                        lng = location.longitude
                        val reg = detectTransitRegion(lat, lng)
                        if (reg == TransitRegion.SZ || reg == TransitRegion.GZ) {
                            scope.launch {
                                ensureMainlandMetro()
                                applyMainlandMtr(reg)
                                refreshNearby()
                            }
                        } else {
                            index?.let { applyMtr(it) }
                            refreshNearby()
                        }
                    }
                }
            }
            fixListener = listener
            // Request GPS and network together off-main-thread so Binder IPCs never stall startup frames.
            withContext(Dispatchers.IO) {
                if (fixListener !== listener) return@withContext
                for (provider in providers) {
                    try {
                        lm.requestLocationUpdates(provider, 1_000L, 5f, listener, android.os.Looper.getMainLooper())
                    } catch (_: Exception) {
                    }
                }
            }
            // Stop listening if nothing arrives — avoids draining battery in deep indoor dead zones.
            delay(12_000L)
            if (fixListener === listener) {
                stopLocationUpdates()
            }
        }
    }

    private fun pushRecent(saved: SavedStop) {
        recent = listOf(saved) + recent.filterNot { it.key == saved.key }.take(7)
    }

    private fun persist() {
        val ctx = app ?: return
        persistDirty = true
        if (persistJob?.isActive == true) return
        persistJob = scope.launch {
            while (persistDirty) {
                persistDirty = false
                delay(1200)
                if (persistDirty) continue
                val snap = capture()
                val saved = savedRoutes
                try {
                    writer.execute { SnapshotStore.write(ctx, snap, saved) }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun capture(): Snapshot = Snapshot(
        at = savedAt,
        tab = tab,
        lat = lat,
        lng = lng,
        radius = radius,
        openKey = openKey,
        stops = stops.map { stop ->
            stop.copy(
                routes = stop.routes.map { route ->
                    val state = statePlain[route.key] ?: return@map route
                    route.copy(state = state, etas = etaPlain[route.key] ?: route.etas)
                },
            )
        },
        mtr = mtr.map { station ->
            station.copy(
                lines = station.lines.map { line ->
                    val board = mtrPlain["${station.sta}|${line.code}"] ?: return@map line
                    line.copy(up = board.up, down = board.down)
                },
            )
        },
        fav = fav,
        recent = recent,
        origin = origin,
        dest = dest,
        planMode = planMode,
        plan = plan,
    )

    private companion object {
        const val TAG = "WusperETA"
        const val AUTO_REFRESH_MS = 20_000L
        const val STALE_MS = 15_000L
    }
}
