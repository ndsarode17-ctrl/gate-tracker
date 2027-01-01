package com.ns.gatetracker

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        Notif.channels(this)
        Reminders.schedule(this)

        web = WebView(this)
        web.setBackgroundColor(Color.BLACK)
        with(web.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowUniversalAccessFromFileURLs = true // notes photos are stored in the app
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView?, cb: ValueCallback<Array<Uri>>?,
                                           params: FileChooserParams?): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = cb
                val pick = Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                startActivityForResult(Intent.createChooser(pick, "Notes photos"), PICK)
                return true
            }
        }
        web.addJavascriptInterface(Bridge(), "Android")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
        handle(intent, first = true)
        if (savedInstanceState == null) pendingPdf = pdfsIn(intent)
        try { getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(netWatch) } catch (e: Exception) {}

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    // ---- offline AI, and telling the screen when the internet comes back
    private fun js(s: String) = runOnUiThread { web.evaluateJavascript(s, null) }
    private val offline by lazy { OfflineAi(applicationContext,
        { id, t -> js("window.onGeminiChunk && onGeminiChunk(" + JSONObject.quote(id) + "," + JSONObject.quote(t) + ")") },
        { id, code, out -> js("window.onGemini && onGemini(" + JSONObject.quote(id) + "," + code + "," + JSONObject.quote(out) + ")") }) }
    private val netWatch = object : android.net.ConnectivityManager.NetworkCallback() {
        private var was = false
        override fun onCapabilitiesChanged(n: android.net.Network, k: android.net.NetworkCapabilities) {
            val ok = k.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            if (ok && !was) js("window.onBackOnline && onBackOnline()")
            was = ok
        }
        override fun onLost(n: android.net.Network) { was = false }
    }
    override fun onDestroy() {
        try { getSystemService(android.net.ConnectivityManager::class.java).unregisterNetworkCallback(netWatch) } catch (e: Exception) {}
        offline.stop()
        super.onDestroy()
    }

    private var pendingOpen: String? = null
    private var pendingPdf: List<Uri> = emptyList()

    // ---- notes PDFs: picked in the app, or shared from a notes app
    private val pdfWork by lazy { java.util.concurrent.Executors.newSingleThreadExecutor() }
    private fun pdfsIn(i: Intent?): List<Uri> {
        if (i == null || i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return emptyList()
        @Suppress("DEPRECATION")
        return try {
            when (i.action) {
                Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.filterNotNull() ?: emptyList()
                else -> emptyList()
            }.filter { it.scheme == "content" }
        } catch (e: Exception) { emptyList() }
    }
    private fun importPdfs(list: List<Uri>) {
        for (u in list.take(10)) pdfWork.execute {
            val r = PdfImport.read(applicationContext, u, photoDir()) { js("window.onPdfProgress && onPdfProgress(" + JSONObject.quote(it) + ")") }
            js("window.onPdf && onPdf($r)")
        }
    }

    private fun handle(i: Intent?, first: Boolean) {
        val open = i?.getStringExtra("open") ?: return
        if (open.isEmpty()) return
        val app = JSONObject.quote(i.getStringExtra("app") ?: "")
        val why = JSONObject.quote(i.getStringExtra("reason") ?: "checkin")
        val pk = JSONObject.quote(i.getStringExtra("pkg") ?: "")
        val js = if (open == "block") "showBlock($app, $why, $pk)" else "openTab(${JSONObject.quote(open)})"
        if (first) pendingOpen = js else web.evaluateJavascript("window.appReady && $js", null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent, first = false)
        importPdfs(pdfsIn(intent))
    }

    override fun onResume() {
        super.onResume()
        BlockService.start(this)
        web.evaluateJavascript("window.onAppResume && onAppResume()", null)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != PICK && requestCode != PICK_PDF) return
        val uris = mutableListOf<Uri>()
        if (resultCode == RESULT_OK && data != null) {
            data.clipData?.let { cd -> for (k in 0 until cd.itemCount) uris.add(cd.getItemAt(k).uri) }
            if (uris.isEmpty()) data.data?.let { uris.add(it) }
        }
        if (requestCode == PICK_PDF) { importPdfs(uris); return }
        fileCallback?.onReceiveValue(uris.toTypedArray())
        fileCallback = null
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("window.onAndroidBack ? window.onAndroidBack() : false") { r ->
            if (r != "true") super.onBackPressed()
        }
    }

    private fun photoDir(): File = File(filesDir, "photos").apply { mkdirs() }

    /** Functions the screens (JavaScript) can call. */
    inner class Bridge {
        private val c get() = this@MainActivity

        @JavascriptInterface fun load(): String = Store.raw(c)
        @JavascriptInterface fun save(json: String) { Store.write(c, json); TargetsWidget.refresh(c) }
        @JavascriptInterface fun ready(): String { val js = pendingOpen ?: ""; pendingOpen = null; val p = pendingPdf; pendingPdf = emptyList(); importPdfs(p); return js }
        @JavascriptInterface fun pickPdf() {
            runOnUiThread {
                val pick = Intent(Intent.ACTION_GET_CONTENT).setType("application/pdf")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                try { @Suppress("DEPRECATION") startActivityForResult(Intent.createChooser(pick, "Notes PDF"), PICK_PDF) }
                catch (e: Exception) { js("window.onPdf && onPdf({err:'No app to pick files was found'})") }
            }
        }

        // lecture app time
        @JavascriptInterface fun hasUsageAccess(): Boolean = Usage.hasAccess(c)
        @JavascriptInterface fun lectureMinutes(pkg: String): Int = Usage.minutesToday(c, pkg)

        // permissions and settings screens
        @JavascriptInterface fun blockerOn(): Boolean = BlockService.isOn(c)
        @JavascriptInterface fun notifOn(): Boolean =
            Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        @JavascriptInterface fun openSettings(which: String) {
            runOnUiThread {
                val i = when (which) {
                    "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                    "accessibility", "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                    "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    "notif" -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                }
                try { startActivity(i) } catch (e: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }

        /** Apps you can choose to block (anything with a home-screen icon). */
        @JavascriptInterface fun listApps(): String {
            val pm = packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val out = JSONArray()
            pm.queryIntentActivities(i, 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .filter { it.first != packageName }
                .sortedBy { it.second.lowercase() }
                .forEach { out.put(JSONObject().put("pkg", it.first).put("label", it.second)) }
            return out.toString()
        }

        // offline AI
        @JavascriptInterface fun online(): Boolean = OfflineAi.online(c)
        @JavascriptInterface fun localStatus(): String = offline.status()
        @JavascriptInterface fun localDownload(model: String, mobileData: Boolean): String = offline.download(model, mobileData)
        @JavascriptInterface fun localCancel() { runOnUiThread { offline.cancel() } }
        @JavascriptInterface fun localRemove() { runOnUiThread { offline.remove() } }
        @JavascriptInterface fun localAsk(id: String, req: String) { offline.ask(id, req) }
        @JavascriptInterface fun notifyAnswer(title: String, text: String) = Notif.remind(c, 5, title, text, "ask")

        // unlock codes from the Claude study page
        @JavascriptInterface fun secret(): String = Store.secret(c)
        @JavascriptInterface fun checkCode(code: String): Boolean =
            code.trim() == Codes.forDate(Store.secret(c), Store.today())

        // focus timer
        @JavascriptInterface fun startTimer(focus: Int, brk: Int, subject: String) =
            TimerService.start(c, focus, brk, subject)
        @JavascriptInterface fun stopTimer() = TimerService.stop(c)
        @JavascriptInterface fun timerState(): String {
            val p = Store.timerPrefs(c)
            val end = p.getLong("endAt", 0)
            val running = p.getBoolean("running", false) && end > System.currentTimeMillis()
            return JSONObject().put("running", running).put("endAt", end)
                .put("kind", p.getString("kind", "focus")).put("subject", p.getString("subject", ""))
                .put("len", p.getInt("len", 25)).toString()
        }
        @JavascriptInterface fun takePomos(): String = Store.takePomos(c)

        // notes photos
        @JavascriptInterface fun savePhoto(name: String, b64: String): String {
            val f = File(photoDir(), name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            f.writeBytes(Base64.decode(b64, Base64.DEFAULT))
            return "file://" + f.absolutePath
        }
        @JavascriptInterface fun deletePhoto(url: String) {
            val f = File(url.removePrefix("file://"))
            if (f.parentFile == photoDir()) f.delete()
        }
        @JavascriptInterface fun photoBase64(url: String): String {
            val f = File(url.removePrefix("file://"))
            return if (f.parentFile == photoDir() && f.exists())
                Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) else ""
        }

        @JavascriptInterface fun versionCode(): Int =
            packageManager.getPackageInfo(packageName, 0).longVersionCode.toInt()

        @JavascriptInterface fun copy(text: String) {
            val cm = getSystemService(android.content.ClipboardManager::class.java)
            cm.setPrimaryClip(android.content.ClipData.newPlainText("GATE Tracker", text))
        }

        // study blocks the Claude study page put in Google Calendar (they carry a [GT:KEY] tag)
        @JavascriptInterface fun calendarOk(): Boolean =
            checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
        @JavascriptInterface fun askCalendar() {
            runOnUiThread { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), 2) }
        }
        @JavascriptInterface fun calendarEvents(daysBack: Int, daysAhead: Int): String {
            val out = JSONArray()
            if (!calendarOk()) return out.toString()
            val day = 86_400_000L
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }
            val from = cal.timeInMillis - daysBack * day
            val to = cal.timeInMillis + daysAhead * day
            val uri = android.provider.CalendarContract.Instances.CONTENT_URI.buildUpon().also {
                android.content.ContentUris.appendId(it, from); android.content.ContentUris.appendId(it, to)
            }.build()
            val cols = arrayOf(android.provider.CalendarContract.Instances.TITLE,
                android.provider.CalendarContract.Instances.DESCRIPTION,
                android.provider.CalendarContract.Instances.BEGIN,
                android.provider.CalendarContract.Instances.END)
            try {
                contentResolver.query(uri, cols, null, null,
                    android.provider.CalendarContract.Instances.BEGIN + " ASC")?.use { c ->
                    while (c.moveToNext()) {
                        val desc = c.getString(1) ?: ""
                        val tag = Regex("\\[GT:([A-Z]+)]").find(desc)?.groupValues?.get(1) ?: continue
                        out.put(JSONObject().put("title", c.getString(0) ?: "").put("key", tag)
                            .put("begin", c.getLong(2)).put("end", c.getLong(3))
                            .put("tasks", desc.substringBefore("[GT:").trim()))
                    }
                }
            } catch (e: Exception) {}
            return out.toString()
        }

        /** Adds a deadline to the phone's main Google calendar (it syncs to Google Calendar). Returns the event id or "". */
        @JavascriptInterface fun addDeadlineEvent(title: String, desc: String, begin: Long, end: Long): String {
            if (checkSelfPermission(Manifest.permission.WRITE_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), 2) }
                return ""
            }
            return try {
                val cal = android.provider.CalendarContract.Calendars.CONTENT_URI
                var calId = -1L
                val cols = arrayOf(android.provider.CalendarContract.Calendars._ID)
                for (sel in listOf(
                    "${android.provider.CalendarContract.Calendars.ACCOUNT_TYPE}='com.google' AND ${android.provider.CalendarContract.Calendars.IS_PRIMARY}=1",
                    "${android.provider.CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL}>=500 AND ${android.provider.CalendarContract.Calendars.VISIBLE}=1")) {
                    contentResolver.query(cal, cols, sel, null, null)?.use { if (it.moveToFirst()) calId = it.getLong(0) }
                    if (calId >= 0) break
                }
                if (calId < 0) return ""
                val v = android.content.ContentValues().apply {
                    put(android.provider.CalendarContract.Events.CALENDAR_ID, calId)
                    put(android.provider.CalendarContract.Events.TITLE, title)
                    put(android.provider.CalendarContract.Events.DESCRIPTION, desc)
                    put(android.provider.CalendarContract.Events.DTSTART, begin)
                    put(android.provider.CalendarContract.Events.DTEND, end)
                    put(android.provider.CalendarContract.Events.EVENT_TIMEZONE, java.util.TimeZone.getDefault().id)
                    put(android.provider.CalendarContract.Events.HAS_ALARM, 1)
                }
                val uri = contentResolver.insert(android.provider.CalendarContract.Events.CONTENT_URI, v) ?: return ""
                val id = android.content.ContentUris.parseId(uri)
                for (m in listOf(2 * 24 * 60, 60)) {   // 2 days before, and 1 hour before
                    contentResolver.insert(android.provider.CalendarContract.Reminders.CONTENT_URI, android.content.ContentValues().apply {
                        put(android.provider.CalendarContract.Reminders.EVENT_ID, id)
                        put(android.provider.CalendarContract.Reminders.MINUTES, m)
                        put(android.provider.CalendarContract.Reminders.METHOD, android.provider.CalendarContract.Reminders.METHOD_ALERT)
                    })
                }
                id.toString()
            } catch (e: Exception) { "" }
        }
        @JavascriptInterface fun deleteEvent(id: String) {
            try {
                contentResolver.delete(android.content.ContentUris.withAppendedId(
                    android.provider.CalendarContract.Events.CONTENT_URI, id.toLong()), null, null)
            } catch (e: Exception) {}
        }

        /** Streams Gemini's answer: text so far goes to window.onGeminiChunk(id, text) as it arrives,
         *  and the end goes to window.onGemini(id, status, body) with all parts joined. */
        @JavascriptInterface fun geminiStream(id: String, key: String, model: String, body: String) {
            Thread {
                var code = -1
                var out: String
                fun js(s: String) = runOnUiThread { web.evaluateJavascript(s, null) }
                try {
                    val url = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/" +
                        java.net.URLEncoder.encode(model, "UTF-8") + ":streamGenerateContent?alt=sse")
                    val con = url.openConnection() as java.net.HttpURLConnection
                    con.requestMethod = "POST"
                    con.connectTimeout = 15000; con.readTimeout = 90000
                    con.doOutput = true
                    con.setRequestProperty("Content-Type", "application/json")
                    con.setRequestProperty("x-goog-api-key", key)
                    con.outputStream.use { it.write(body.toByteArray()) }
                    code = con.responseCode
                    if (code !in 200..299) {
                        out = con.errorStream?.bufferedReader()?.readText() ?: ""
                    } else {
                        val text = StringBuilder()
                        val extra = org.json.JSONArray()
                        var last = 0L
                        con.inputStream.bufferedReader().useLines { lines ->
                            for (line in lines) {
                                if (!line.startsWith("data:")) continue
                                val j = try { JSONObject(line.substring(5).trim()) } catch (e: Exception) { continue }
                                val parts = j.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                                for (k in 0 until parts.length()) {
                                    val pt = parts.getJSONObject(k)
                                    if (pt.optBoolean("thought")) continue
                                    if (pt.has("text")) text.append(pt.getString("text")) else extra.put(pt)
                                }
                                val now = System.currentTimeMillis()
                                if (text.isNotEmpty() && now - last > 120) {
                                    last = now
                                    js("window.onGeminiChunk && onGeminiChunk(" + JSONObject.quote(id) + "," + JSONObject.quote(text.toString()) + ")")
                                }
                            }
                        }
                        val all = org.json.JSONArray()
                        if (text.isNotEmpty()) all.put(JSONObject().put("text", text.toString()))
                        for (k in 0 until extra.length()) all.put(extra.get(k))
                        out = JSONObject().put("candidates", org.json.JSONArray().put(
                            JSONObject().put("content", JSONObject().put("parts", all)))).toString()
                    }
                } catch (e: Exception) { out = e.javaClass.simpleName + ": " + (e.message ?: "network error") }
                js("window.onGemini && onGemini(" + JSONObject.quote(id) + "," + code + "," + JSONObject.quote(out) + ")")
            }.start()
        }

        /** Calls Gemini on a background thread; the answer comes back through window.onGemini(id, status, body). */
        @JavascriptInterface fun gemini(id: String, key: String, model: String, body: String) {
            Thread {
                var code = -1
                var text: String
                try {
                    val url = java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/" +
                        java.net.URLEncoder.encode(model, "UTF-8") + ":generateContent")
                    val con = url.openConnection() as java.net.HttpURLConnection
                    con.requestMethod = "POST"
                    con.connectTimeout = 15000; con.readTimeout = 90000
                    con.doOutput = true
                    con.setRequestProperty("Content-Type", "application/json")
                    con.setRequestProperty("x-goog-api-key", key)
                    con.outputStream.use { it.write(body.toByteArray()) }
                    code = con.responseCode
                    text = (if (code in 200..299) con.inputStream else con.errorStream)?.bufferedReader()?.readText() ?: ""
                } catch (e: Exception) { text = e.javaClass.simpleName + ": " + (e.message ?: "network error") }
                val js = "window.onGemini && onGemini(" + JSONObject.quote(id) + "," + code + "," + JSONObject.quote(text) + ")"
                runOnUiThread { web.evaluateJavascript(js, null) }
            }.start()
        }

        /** Screen time per app for the last n days: {labels:{pkg:label}, days:[{date, apps:{pkg:min}}]} */
        @JavascriptInterface fun screenTime(n: Int): String {
            val out = JSONObject(); val days = JSONArray(); val labels = JSONObject()
            if (!Usage.hasAccess(c)) return out.put("days", days).put("labels", labels).toString()
            val skip = Usage.notApps(c)
            val cats = JSONObject()
            val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            for (k in 0 until n.coerceIn(1, 14)) {
                val start = Usage.dayStart(k)
                val end = if (k == 0) System.currentTimeMillis() else Usage.dayStart(k - 1)
                val apps = JSONObject()
                for ((pkg, m) in Usage.minutesByApp(c, start, end)) {
                    if (pkg in skip) continue
                    // apps without an icon in the app drawer are system parts (launchers, services): skip them
                    if (packageManager.getLaunchIntentForPackage(pkg) == null) continue
                    apps.put(pkg, m)
                    if (!labels.has(pkg)) {
                        val info = try { packageManager.getApplicationInfo(pkg, 0) } catch (e: Exception) { null }
                        labels.put(pkg, info?.let { packageManager.getApplicationLabel(it).toString() } ?: pkg.substringAfterLast('.'))
                        // Play Store category: 0 game, 2 video, 4 social (used to suggest apps to block)
                        if (info != null) cats.put(pkg, info.category)
                    }
                }
                days.put(JSONObject().put("date", fmt.format(java.util.Date(start))).put("apps", apps))
            }
            return out.put("days", days).put("labels", labels).put("cats", cats).toString()
        }

        // Do Not Disturb during focus
        @JavascriptInterface fun dndOk(): Boolean = getSystemService(android.app.NotificationManager::class.java).isNotificationPolicyAccessGranted
        @JavascriptInterface fun askDnd() {
            runOnUiThread { try { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) } catch (e: Exception) {} }
        }

        @JavascriptInterface fun rescheduleReminders() = Reminders.schedule(c)

        @JavascriptInterface fun openUrl(url: String) {
            runOnUiThread {
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) {}
            }
        }

        @JavascriptInterface fun openApp(pkg: String) {
            runOnUiThread {
                packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
            }
        }

        /** Leave the block screen: go to the home screen, not back to the blocked app. */
        @JavascriptInterface fun aiLimits(): String = AiLimits.all(c).toString()
        @JavascriptInterface fun aiRestore(json: String) = AiLimits.restore(c, json)
        @JavascriptInterface fun deviceName(): String = Build.MODEL ?: "device"
        @JavascriptInterface fun aiForget(pkg: String) = AiLimits.forget(c, pkg)
        /** Apps that are always allowed (payments, calls, maps...). */
        @JavascriptInterface fun essentialApps(): String = JSONArray(Essential.all(c).toList()).toString()

        @JavascriptInterface fun goHome() {
            runOnUiThread {
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    companion object { const val PICK = 7; const val PICK_PDF = 8 }
}
