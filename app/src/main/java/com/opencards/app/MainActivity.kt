// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast

import java.util.HashSet
import java.util.Locale

class MainActivity : Activity() {
    companion object {
        private const val REQUEST_EXPORT_CARDS = 701
        private const val REQUEST_IMPORT_CARDS = 702
        private const val REQUEST_WALLET_ROLE = 703
        private const val REQUEST_NOTIFICATIONS = 704
        private const val STATE_SETTINGS_OPEN = "settings_open"
        private const val STATE_SETTINGS_SCROLL = "settings_scroll"
    }

    private val ui = Handler(Looper.getMainLooper())
    private val cards: MutableList<Card> = ArrayList()
    private lateinit var p: Palette
    private lateinit var cardsView: CardsView
    private lateinit var settingsView: SettingsView
    private var activeUid = ""
    private var settingsOpen = false
    private var screenOff = true
    private var quickApplying = false
    private var nfcAdapter: NfcAdapter? = null
    private var readerModeOn = false
    private var resumed = false
    private var lastScannedUid = ""
    private var lastScannedAt = 0L
    private var addDialogOpen = false
    private var addSession: CardDialog.AddSession? = null
    private lateinit var rootView: FrameLayout
    private lateinit var content: FrameLayout
    private var nfcReceiverRegistered = false

    private val nfcStateReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (NfcAdapter.ACTION_ADAPTER_STATE_CHANGED == intent?.action) {
                updateNfcState()
            }
        }
    }

    private val selectedListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (Settings.SELECTED_UID != key) return@OnSharedPreferenceChangeListener
            val selected = Uid.normalize(Settings.selectedUid(this))
            ui.post {
                if (isFinishing || isDestroyed) return@post
                setActiveUid(if (selected.isEmpty())
                    NfcController.DEFAULT_UID else selected)
            }
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Logs.init(this)
        Logs.setMaskUids(Settings.hideLogUid(this))
        p = ThemeManager.resolve(this)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        cards.clear()
        cards.addAll(CardStore.load(this))
        activeUid = Uid.normalize(Settings.selectedUid(this))
        if (NfcController.DEFAULT_UID == activeUid) activeUid = ""

        buildUi()
        setContentView(rootView)
        if (savedInstanceState != null
            && savedInstanceState.getBoolean(STATE_SETTINGS_OPEN, false)) {
            showSettings(false)
            settingsView.restoreScroll(savedInstanceState.getInt(STATE_SETTINGS_SCROLL, 0))
        } else {
            showCards()
        }
        applyWindow()
        Settings.registerListener(this, selectedListener)
        ShortcutSync.update(this, cards)
        Logs.info("APP", "OpenCards started")

        cardsView.render()
        requestRootAccess()
    }

    override fun onResume() {
        super.onResume()
        if (::p.isInitialized && ThemeManager.resolve(this).dark != p.dark) {
            recreate()
            return
        }
        resumed = true
        registerNfcReceiver()
        updateNfcState()
        refreshNfcReader()
        loadScreenOffState()
        AutoDisable.ensure(this)
        EmulationNotification.sync(this)
        if (settingsOpen && ::settingsView.isInitialized) {
            settingsView.refresh()
        }
    }

    private fun isNfcOn(): Boolean {
        return nfcAdapter != null && nfcAdapter!!.isEnabled
    }

    private fun updateNfcState() {
        val enabled = isNfcOn()
        if (::cardsView.isInitialized) cardsView.setNfcEnabled(enabled)
        addSession?.setNfcEnabled(enabled)
        if (enabled && activeUid.isEmpty()) readActiveUid()
    }

    private fun registerNfcReceiver() {
        if (nfcReceiverRegistered) return
        val filter = IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED)
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(nfcStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(nfcStateReceiver, filter)
            }
            nfcReceiverRegistered = true
        } catch (ignored: Exception) {
        }
    }

    private fun unregisterNfcReceiver() {
        if (!nfcReceiverRegistered) return
        try {
            unregisterReceiver(nfcStateReceiver)
        } catch (ignored: Exception) {
        }
        nfcReceiverRegistered = false
    }

    private fun loadScreenOffState() {
        Thread {
            val value = NfcController.getScreenOff()
            ui.post { screenOff = value }
        }.start()
    }

    private fun requestRootAccess() {
        Thread {
            val info = NfcController.requestRoot()
            Logs.info("ROOT", if (info.granted)
                "access granted" else "access not granted")
            if (!info.granted) {
                ui.post { toast(getString(R.string.toast_root_missing)) }
            }
        }.start()
    }

    override fun onPause() {
        resumed = false
        unregisterNfcReceiver()
        stopNfcReader()
        super.onPause()
    }

    override fun onDestroy() {
        addSession?.dismiss()
        addSession = null
        addDialogOpen = false
        Settings.unregisterListener(this, selectedListener)
        unregisterNfcReceiver()
        stopNfcReader()
        super.onDestroy()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (settingsOpen) {
            showCards()
            return
        }
        super.onBackPressed()
    }

    private fun buildUi() {
        rootView = FrameLayout(this)
        rootView.setBackgroundColor(p.bg)

        val column = Ui.column(this)
        column.setLayoutParams(FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        rootView.addView(column)

        content = FrameLayout(this)
        column.addView(content, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        cardsView = CardsView(this, p, cards, object : CardsView.Callbacks {
            override fun onAdd(card: Card) {
                addCard(card)
            }

            override fun onUpdate(card: Card, name: String, uid: String, hideUid: Boolean) {
                updateCard(card, name, uid, hideUid)
            }

            override fun onDelete(card: Card) {
                deleteCard(card)
            }

            override fun onToggleApply(card: Card) {
                toggleApply(card)
            }

            override fun onReorder() {
                reorderCards()
            }

            override fun onAddRequested() {
                openAddCardDialog()
            }

            override fun onToggleHide(card: Card) {
                toggleHide(card)
            }

            override fun onShowTools() {
                showCardsTools()
            }

            override fun onRefreshActive() {
                refreshActiveUid()
            }
        })
        cardsView.setActiveUid(activeUid)
        cardsView.setNfcEnabled(isNfcOn())
        cardsView.setActivePanelVisible(Settings.showActivePanel(this))
        content.addView(cardsView.getView(), full())

        settingsView = SettingsView(this, p, object : SettingsView.Callbacks {
            override fun onLanguageChanged() {
                recreate()
            }

            override fun onThemeChanged() {
                recreate()
            }

            override fun onPrivacyChanged() {
                cardsView.refreshActiveInfo()
                EmulationNotification.sync(this@MainActivity)
            }

            override fun onHideLogUidChanged(hidden: Boolean) {
                Logs.setMaskUids(hidden)
            }

            override fun onActivePanelChanged(visible: Boolean) {
                cardsView.setActivePanelVisible(visible)
            }

            override fun onOpenXposed() {
                openXposed()
            }

            override fun onImportCards() {
                importCards()
            }

            override fun onExportCards() {
                exportCards()
            }

            override fun onWalletRole() {
                requestWalletRole()
            }

            override fun onScreenOffChanged(on: Boolean) {
                screenOff = on
            }

            override fun onNotificationChanged(enabled: Boolean) {
                Settings.setShowNotification(this@MainActivity, enabled)
                if (!enabled) {
                    EmulationNotification.cancel(this@MainActivity)
                    return
                }
                if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                        REQUEST_NOTIFICATIONS)
                } else {
                    EmulationNotification.sync(this@MainActivity)
                }
            }

            override fun onBack() {
                showCards()
            }
        })
        content.addView(settingsView.getView(), full())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_SETTINGS_OPEN, settingsOpen)
        if (::settingsView.isInitialized) {
            outState.putInt(STATE_SETTINGS_SCROLL, settingsView.scrollPosition())
        }
        super.onSaveInstanceState(outState)
    }

    private fun showCards() {
        settingsOpen = false
        cardsView.setActivePanelVisible(Settings.showActivePanel(this))
        cardsView.getView().visibility = View.VISIBLE
        settingsView.getView().visibility = View.GONE
        if (activeUid.isEmpty()) readActiveUid()
    }

    private fun showSettings() {
        showSettings(true)
    }

    private fun showSettings(resetScroll: Boolean) {
        settingsOpen = true
        cardsView.getView().visibility = View.GONE
        settingsView.getView().visibility = View.VISIBLE
        if (resetScroll) settingsView.resetScroll()
        settingsView.refresh()
    }

    private fun full(): ViewGroup.LayoutParams {
        return FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    @Suppress("DEPRECATION")
    private fun applyWindow() {
        val window = getWindow()
        window.setStatusBarColor(Color.TRANSPARENT)
        window.setNavigationBarColor(Color.TRANSPARENT)
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false)
        }
        window.setBackgroundDrawable(ColorDrawable(p.bg))
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val controller: WindowInsetsController? = window.getInsetsController()
            if (controller != null) {
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                controller.setSystemBarsAppearance(if (p.dark) 0 else mask, mask)
            }
        }
        rootView.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(0, bars.top, 0, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(0, insets.systemWindowInsetTop, 0, insets.systemWindowInsetBottom)
            }
            insets
        }
        rootView.requestApplyInsets()
    }

    private fun readActiveUid() {
        readActiveUid(false)
    }

    private fun refreshActiveUid() {
        readActiveUid(true)
    }

    private fun readActiveUid(force: Boolean) {
        if (!isNfcOn()) {
            if (::cardsView.isInitialized) cardsView.setNfcEnabled(false)
            if (force) toast(getString(R.string.toast_nfc_off))
            return
        }
        if (force) cardsView.setActiveRefreshing(true)
        Thread {
            val uid = NfcController.readUid(this)
            ui.post {
                if (force) cardsView.setActiveRefreshing(false)
                if (isFinishing || isDestroyed || uid == null) {
                    if (force) toast(getString(R.string.toast_refresh_failed))
                    return@post
                }
                if (!force && activeUid.isNotEmpty()) return@post
                setActiveUid(uid)
                if (force && NfcController.DEFAULT_UID == Uid.normalize(uid)) {
                    Settings.setSelectedUid(this, "")
                    AutoDisable.cancel(this)
                }
                Logs.debug("NFC", "read active uid=" + Uid.format(uid))
            }
        }.start()
    }

    private fun addCard(card: Card) {
        cards.add(card)
        CardStore.save(this, cards)
        cardsView.render()
        updateShortcuts()
        Logs.info("CARD", "added uid=" + Uid.format(card.uid))
        toast(getString(R.string.toast_card_added))
    }

    private fun reorderCards() {
        CardStore.save(this, cards)
        updateShortcuts()
        Logs.info("CARD", "reordered")
    }

    private fun updateCard(card: Card, name: String, uid: String, hideUid: Boolean) {
        card.name = name
        card.uid = uid
        card.hideUid = hideUid
        CardStore.save(this, cards)
        cardsView.render()
        updateShortcuts()
        Logs.info("CARD", "updated uid=" + Uid.format(card.uid))
        toast(getString(R.string.toast_card_updated))
    }

    private fun deleteCard(card: Card) {
        cards.remove(card)
        CardStore.save(this, cards)
        cardsView.render()
        updateShortcuts()
        Logs.info("CARD", "deleted uid=" + Uid.format(card.uid))
        toast(getString(R.string.toast_card_deleted))
    }

    private fun toggleHide(card: Card) {
        card.hideUid = !card.hideUid
        CardStore.save(this, cards)
        cardsView.render()
        updateShortcuts()
        Logs.info("CARD", "uid visibility changed uid=" + Uid.format(card.uid))
        toast(getString(if (card.hideUid)
            R.string.toast_uid_hidden else R.string.toast_uid_shown))
    }

    private fun showCardsTools() {
        ActionSheet.show(this, p, null,
            ActionSheet.Item(getString(R.string.add_card),
                R.drawable.ic_add, p.primary, Runnable { openAddCardDialog() }),
            ActionSheet.Item(getString(if (screenOff)
                R.string.screen_off_disable else R.string.screen_off_enable),
                R.drawable.ic_wave, p.onSurface,
                Runnable { toggleScreenOff(screenOff) }),
            ActionSheet.Item(getString(R.string.settings_title),
                R.drawable.ic_settings, p.onSurface,
                Runnable { ui.postDelayed({ showSettings() }, 220L) }))
    }

    private fun toggleScreenOff(current: Boolean) {
        val next = !current
        if (next) {
            Thread {
                val info = NfcController.xposedInfo(this)
                ui.post {
                    if (isFinishing || isDestroyed) return@post
                    if (info.state != "active") {
                        toast(getString(R.string.toast_xposed_required))
                        return@post
                    }
                    applyScreenOff(true)
                }
            }.start()
            return
        }
        applyScreenOff(false)
    }

    private fun applyScreenOff(next: Boolean) {
        Logs.info("NFC", "screen-off " + (if (next) "enabled" else "disabled"))
        Thread {
            NfcController.setScreenOff(next)
            ui.post {
                if (isFinishing || isDestroyed) return@post
                screenOff = next
                toast(getString(if (next) R.string.toast_screen_on else R.string.toast_screen_off))
                if (settingsOpen && ::settingsView.isInitialized) settingsView.refresh()
            }
        }.start()
    }

    private fun exportCards() {
        if (cards.isEmpty()) {
            toast(getString(R.string.export_empty))
            return
        }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.setType("application/json")
        intent.putExtra(Intent.EXTRA_TITLE, "nfc-cards.json")
        try {
            startActivityForResult(intent, REQUEST_EXPORT_CARDS)
        } catch (e: Exception) {
            Log.w("CardIO", "Cannot open export picker", e)
            toast(getString(R.string.export_failed))
        }
    }

    private fun importCards() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.setType("*/*")
        intent.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
            "application/json", "text/plain", "application/octet-stream"))
        intent.putExtra("android.provider.extra.INITIAL_URI",
            Uri.parse("content://com.android.externalstorage.documents/root/primary"))
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivityForResult(intent, REQUEST_IMPORT_CARDS)
        } catch (e: Exception) {
            Log.w("CardIO", "Cannot open import picker", e)
            toast(getString(R.string.import_failed))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>,
                                           grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATIONS) return
        val granted = grantResults.isNotEmpty()
            && grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (granted) {
            EmulationNotification.sync(this)
            return
        }
        Settings.setShowNotification(this, false)
        EmulationNotification.cancel(this)
        toast(getString(R.string.notification_permission_denied))
        if (::settingsView.isInitialized) settingsView.refresh()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_WALLET_ROLE) {
            val held = isWalletRoleHeld()
            Logs.info("WALLET", if (held) "role held" else "role not held")
            toast(getString(if (held)
                R.string.wallet_role_set else R.string.wallet_role_not_set))
            if (::settingsView.isInitialized) settingsView.refresh()
            return
        }
        if (resultCode != RESULT_OK || data == null) return
        val uri = data.getData() ?: return

        if (requestCode == REQUEST_EXPORT_CARDS) {
            val snapshot = ArrayList<Card>(cards)
            Thread {
                try {
                    CardIO.exportTo(this, uri, snapshot)
                    Logs.info("IO", "exported cards=" + snapshot.size)
                    ui.post {
                        toast(getString(R.string.export_success,
                            snapshot.size))
                    }
                } catch (e: Exception) {
                    Logs.error("IO", "export failed")
                    Log.w("CardIO", "Export failed", e)
                    ui.post { toast(getString(R.string.export_failed)) }
                }
            }.start()
        } else if (requestCode == REQUEST_IMPORT_CARDS) {
            Thread {
                try {
                    val result = CardIO.importFrom(this, uri)
                    Logs.info("IO", "import parsed=" + result.cards.size)
                    ui.post { applyImport(result) }
                } catch (e: Exception) {
                    Logs.error("IO", "import failed")
                    Log.w("CardIO", "Import failed", e)
                    ui.post { toast(getString(R.string.import_failed)) }
                }
            }.start()
        }
    }

    private fun applyImport(result: CardIO.ImportResult) {
        if (result.cards.isEmpty() && result.invalid == 0) {
            toast(getString(R.string.import_empty))
            return
        }

        var added = 0
        var skipped = result.invalid
        val known = HashSet<String>()
        for (card in cards) known.add(Uid.normalize(card.uid))
        for (card in result.cards) {
            if (!known.add(Uid.normalize(card.uid))) {
                skipped++
                continue
            }
            cards.add(card)
            added++
        }

        if (added > 0) {
            CardStore.save(this, cards)
            cardsView.render()
            updateShortcuts()
            Logs.info("IO", "import added=" + added + " skipped=" + skipped)
        }
        toast(getString(R.string.import_result, added, skipped))
    }

    private fun toggleApply(card: Card) {
        if (quickApplying) return
        val reset = activeUid.isNotEmpty()
            && Uid.normalize(card.uid) == activeUid
        quickApplying = true
        cardsView.setBusy(card, reset, true)
        Logs.info("CARD", if (reset) "reset requested"
            else "apply requested uid=" + Uid.format(card.uid))
        Thread {
            val ok = if (reset)
                NfcController.resetUid(this)
            else
                NfcController.applyUid(this, card.uid)
            ui.post {
                quickApplying = false
                if (isFinishing || isDestroyed) return@post
                cardsView.setBusy(card, false, false)
                if (ok) {
                    val uid = if (reset) NfcController.DEFAULT_UID else card.uid
                    Settings.setSelectedUid(this, if (reset) "" else Uid.normalize(card.uid))
                    setActiveUid(uid)
                    Logs.info("CARD", if (reset) "reset done"
                        else "apply done uid=" + Uid.format(card.uid))
                    toast(if (reset)
                        getString(R.string.toast_reset_done)
                    else
                        getString(R.string.toast_applied, displayUid(card)))
                } else {
                    Logs.error("CARD", if (reset) "reset failed" else "apply failed")
                    toast(getString(if (reset)
                        R.string.toast_reset_failed else R.string.toast_apply_failed))
                }
            }
        }.start()
    }

    private fun displayUid(card: Card?): String {
        return if (card != null && card.hideUid) Uid.mask() else Uid.format(card?.uid)
    }

    private fun setActiveUid(uid: String) {
        activeUid = Uid.normalize(uid)
        if (::cardsView.isInitialized) cardsView.setActiveUid(activeUid)
        refreshNfcReader()
    }

    private fun updateShortcuts() {
        syncSelected()
        ShortcutSync.update(this, cards)
    }

    private fun syncSelected() {
        val selected = Uid.normalize(Settings.selectedUid(this))
        if (selected.isEmpty()) return
        if (NfcController.DEFAULT_UID == selected) {
            Settings.setSelectedUid(this, "")
            AutoDisable.cancel(this)
            if (activeUid == selected) setActiveUid(NfcController.DEFAULT_UID)
            return
        }
        for (card in cards) {
            if (selected == Uid.normalize(card.uid)) return
        }
        Settings.setSelectedUid(this, "")
        if (activeUid == selected) setActiveUid(NfcController.DEFAULT_UID)
    }

    private fun canScanTags(): Boolean {
        return addDialogOpen || activeUid.isEmpty()
            || NfcController.DEFAULT_UID == activeUid
    }

    private fun refreshNfcReader() {
        if (!resumed || !canScanTags()) {
            stopNfcReader()
            return
        }
        if (nfcAdapter == null) nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        val adapter = nfcAdapter
        if (adapter == null || !adapter.isEnabled) {
            stopNfcReader()
            return
        }
        if (readerModeOn) return
        val options = Bundle()
        options.putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250)
        try {
            adapter.enableReaderMode(this, { tag -> onTagDiscovered(tag) },
                NfcAdapter.FLAG_READER_NFC_A
                    or NfcAdapter.FLAG_READER_NFC_B
                    or NfcAdapter.FLAG_READER_NFC_F
                    or NfcAdapter.FLAG_READER_NFC_V
                    or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                options)
            readerModeOn = true
        } catch (e: Exception) {
            Log.w("NfcReader", "Could not enable reader mode", e)
        }
    }

    private fun stopNfcReader() {
        if (!readerModeOn) return
        readerModeOn = false
        val adapter = nfcAdapter ?: return
        try {
            adapter.disableReaderMode(this)
        } catch (e: Exception) {
            Log.w("NfcReader", "Could not disable reader mode", e)
        }
    }

    private fun onTagDiscovered(tag: Tag) {
        runOnUiThread { handleTag(tag) }
    }

    private fun openAddCardDialog(scannedUid: String? = null) {
        if (addDialogOpen || isFinishing || isDestroyed) return
        addDialogOpen = true
        if (scannedUid == null) lastScannedUid = ""
        var session: CardDialog.AddSession? = null
        session = CardDialog.showAdd(this, p, isNfcOn(),
            CardDialog.OnSave { name, uid, hideUid ->
                addCard(Card(name, uid, hideUid))
            },
            Runnable {
                if (addSession === session) {
                    addSession = null
                    addDialogOpen = false
                    refreshNfcReader()
                }
            })
        addSession = session
        if (scannedUid != null) session.setScannedUid(scannedUid)
        refreshNfcReader()
    }

    private fun handleTag(tag: Tag?) {
        if (tag == null || isFinishing || isDestroyed) return
        if ((!hasWindowFocus() && !addDialogOpen) || !canScanTags()) return
        val id = tag.getId()
        if (id == null || id.isEmpty()) return
        val sb = StringBuilder()
        for (b in id) {
            if (sb.isNotEmpty()) sb.append(':')
            sb.append(String.format(Locale.US, "%02X", b.toInt() and 0xff))
        }
        val uid = sb.toString()
        val now = SystemClock.elapsedRealtime()
        if (uid == lastScannedUid && now - lastScannedAt < 3000L) return
        lastScannedUid = uid
        lastScannedAt = now
        if (!Uid.valid(uid)) {
            toast(getString(R.string.tag_unsupported))
            return
        }
        val session = addSession
        if (addDialogOpen && session != null) {
            session.setScannedUid(uid)
            return
        }
        if (canScanTags()) {
            openAddCardDialog(uid)
        }
    }

    @SuppressLint("InlinedApi")
    private fun requestWalletRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            val manager = getSystemService(RoleManager::class.java)
            if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_WALLET)) {
                if (manager.isRoleHeld(RoleManager.ROLE_WALLET)) {
                    toast(getString(R.string.wallet_role_set))
                    return
                }
                Logs.info("WALLET", "request default role")
                try {
                    startActivityForResult(manager.createRequestRoleIntent(RoleManager.ROLE_WALLET),
                        REQUEST_WALLET_ROLE)
                    return
                } catch (ignored: Exception) {
                }
            }
        }
        Logs.error("WALLET", "default role unavailable")
        toast(getString(R.string.wallet_role_unavailable))
    }

    @SuppressLint("InlinedApi")
    private fun isWalletRoleHeld(): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val manager = getSystemService(RoleManager::class.java)
        return manager != null && manager.isRoleHeld(RoleManager.ROLE_WALLET)
    }

    private fun openXposed() {
        Logs.info("XPOSED", "open manager")
        toast(getString(R.string.toast_xposed_opening))
        Thread {
            var opened = NfcController.openXposed(this)
            if (!opened) opened = openXposedDirect()
            if (!opened) {
                Logs.error("XPOSED", "manager not found")
                ui.post { toast(getString(R.string.toast_xposed_missing)) }
            }
        }.start()
    }

    private fun openXposedDirect(): Boolean {
        val packages = arrayOf(
            "org.matrix.vector.manager",
            "org.lsposed.manager",
            "org.lsposed.manager.debug",
            "io.github.lsposed.manager",
            "org.lsposed.lspatch"
        )
        for (pkg in packages) {
            val intent = getPackageManager().getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try {
                    startActivity(intent)
                    return true
                } catch (ignored: Exception) {
                }
            }
        }
        return false
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
