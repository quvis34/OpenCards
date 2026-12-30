// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/** Opens OpenCards when the Quick Settings tile is long-pressed. */
class TilePreferencesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }
}
