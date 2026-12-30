// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quickaccesswallet.GetWalletCardsCallback
import android.service.quickaccesswallet.GetWalletCardsRequest
import android.service.quickaccesswallet.GetWalletCardsResponse
import android.service.quickaccesswallet.QuickAccessWalletService
import android.service.quickaccesswallet.SelectWalletCardRequest
import android.service.quickaccesswallet.WalletCard
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.widget.Toast

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Supplies cards to Android's Quick Access Wallet, which is shown on the
 * lock screen and in the power menu on Android 11+.
 */
@SuppressLint("NewApi")
class WalletService : QuickAccessWalletService() {
    private val ui = Handler(Looper.getMainLooper())
    private var io: ExecutorService? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT < 30) {
            stopSelf()
            return
        }
        io = Executors.newSingleThreadExecutor()
    }

    override fun onDestroy() {
        io?.shutdownNow()
        super.onDestroy()
    }

    override fun onWalletCardsRequested(
        request: GetWalletCardsRequest,
        callback: GetWalletCardsCallback
    ) {
        if (io == null) return
        Log.d(
            "WalletService", "request max=" + request.maxCards +
                " " + request.cardWidthPx + "x" + request.cardHeightPx +
                " pid=" + android.os.Process.myPid()
        )
        val maxCards = request.maxCards.coerceAtLeast(1)
        val width = if (request.cardWidthPx > 0) request.cardWidthPx else 640
        val height = if (request.cardHeightPx > 0) request.cardHeightPx else 400

        // Answer synchronously and as cheaply as possible. On low-memory devices the
        // wallet process can be killed moments after a request; queuing work onto an
        // executor risks losing the callback (and SystemUI then shows "add a card").
        val result = ArrayList<WalletCard>()
        var selected = 0
        try {
            val cards = CardStore.load(this)
            val selectedUid = Uid.normalize(Settings.selectedUid(this))
            val open = PendingIntent.getActivity(
                this, 1,
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            var count = 0
            for (card in cards) {
                if (count >= maxCards) break
                val uid = Uid.normalize(card.uid)
                if (!Uid.valid(uid)) continue

                val name = if (card.name.trim().isEmpty()) {
                    getString(R.string.default_card_name)
                } else {
                    card.name.trim()
                }
                val image = renderCard(card, name, width, height)
                val walletCard = WalletCard.Builder(
                    uid,
                    WalletCard.CARD_TYPE_NON_PAYMENT,
                    Icon.createWithBitmap(image),
                    name,
                    open
                )
                    .setCardIcon(Icon.createWithResource(this, R.drawable.ic_cards))
                    .setCardLabel(name)
                    .build()
                result.add(walletCard)
                if (uid == selectedUid) selected = result.size - 1
                count++
            }
        } catch (e: Exception) {
            Log.w("WalletService", "build cards failed", e)
            result.clear()
            selected = 0
        }
        Log.d("WalletService", "response cards=" + result.size + " selected=" + selected)
        try {
            callback.onSuccess(GetWalletCardsResponse(result, selected))
            Log.d("WalletService", "callback success")
        } catch (e: Exception) {
            Log.w("WalletService", "callback failed", e)
        }
    }

    override fun onWalletCardSelected(request: SelectWalletCardRequest) {
        if (io == null) return
        val uid = Uid.normalize(request.cardId)
        if (!Uid.valid(uid)) return

        val executor = io ?: return
        executor.execute {
            val ok = NfcController.applyUid(this, uid)
            var name = Uid.format(uid)
            if (ok) {
                Settings.setSelectedUid(this, uid)
                for (card in CardStore.load(this)) {
                    if (uid == Uid.normalize(card.uid)) {
                        if (card.name.trim().isNotEmpty()) name = card.name.trim()
                        break
                    }
                }
            }
            val result = ok
            val label = name
            ui.post {
                Toast.makeText(
                    this,
                    if (result) {
                        getString(R.string.toast_card_applied, label)
                    } else {
                        getString(R.string.toast_apply_failed)
                    },
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onWalletDismissed() {
    }

    private fun renderCard(
        card: Card,
        name: String,
        requestedWidth: Int,
        requestedHeight: Int
    ): Bitmap {
        val width = requestedWidth.coerceIn(240, 480)
        val height = requestedHeight.coerceIn(150, 280)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            0xFF3A0C13.toInt(), 0xFF1E0508.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        // Contactless mark.
        val cx = width * 0.84f
        val cy = height * 0.28f
        val unit = minOf(width, height).toFloat()
        val wave = Paint(Paint.ANTI_ALIAS_FLAG)
        wave.style = Paint.Style.STROKE
        wave.strokeCap = Paint.Cap.ROUND
        wave.strokeWidth = unit * 0.014f
        wave.color = 0xFFF2C6CB.toInt()
        canvas.drawCircle(
            cx - unit * 0.11f, cy + unit * 0.03f, unit * 0.012f,
            fillPaint(0xFFF2C6CB.toInt())
        )
        for (i in 1..3) {
            val radius = unit * (0.055f + i * 0.045f)
            val box = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            val path = Path()
            path.addArc(box, -55f, 110f)
            canvas.drawPath(path, wave)
        }

        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        text.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        text.color = 0xFFF2C6CB.toInt()
        text.textSize = height * 0.105f
        val left = width * 0.075f
        val maxText = width * 0.66f
        val title = TextUtils.ellipsize(
            name, TextPaint(text), maxText,
            TextUtils.TruncateAt.END
        ).toString()
        canvas.drawText(title, left, height * 0.47f, text)

        val uidPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        uidPaint.typeface = Typeface.create("monospace", Typeface.NORMAL)
        uidPaint.color = 0xFFD9A7AD.toInt()
        uidPaint.textSize = height * 0.073f
        val uid = if (card.hideUid || Settings.hideWalletUid(this)) {
            Uid.mask()
        } else {
            Uid.format(card.uid)
        }
        canvas.drawText(uid, left, height * 0.66f, uidPaint)

        val brand = Paint(Paint.ANTI_ALIAS_FLAG)
        brand.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        brand.color = 0x99F2C6CB.toInt()
        brand.textSize = height * 0.047f
        brand.letterSpacing = 0.12f
        canvas.drawText("OPENCARDS", left, height * 0.19f, brand)
        // QuickAccessWallet rejects software bitmaps; the card image must be HARDWARE.
        val hardware = try {
            bitmap.copy(Bitmap.Config.HARDWARE, false)
        } catch (t: Throwable) {
            Log.w("WalletService", "hardware copy failed", t)
            null
        }
        if (hardware == null) {
            Log.w("WalletService", "hardware copy returned null")
            return bitmap
        }
        bitmap.recycle()
        return hardware
    }

    private fun fillPaint(color: Int): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.FILL
        p.color = color
        return p
    }
}
