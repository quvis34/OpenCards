// SPDX-License-Identifier: AGPL-3.0-or-later
package com.opencards.app

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class XposedHook : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != "com.android.nfc") return
        try {
            val nfcService = XposedHelpers.findClass(
                "com.android.nfc.NfcService", lpparam.classLoader
            )
            XposedHelpers.findAndHookMethod(
                nfcService,
                "applyScreenState",
                Int::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try {
                            val sp = XposedHelpers.findClass(
                                "android.os.SystemProperties", lpparam.classLoader
                            )
                            val v = XposedHelpers.callStaticMethod(
                                sp, "get",
                                "persist.nfcuid.screenoff", "1"
                            ) as String
                            if (v == "0") return
                            val s = param.args[0] as Int
                            if (s == 1 || s == 2 || s == 4) {
                                param.args[0] = 8
                                XposedBridge.log(
                                    "OpenCards: screen off/locked -> forcing ON_UNLOCKED"
                                )
                            }
                        } catch (t: Throwable) {
                            XposedBridge.log(t)
                        }
                    }
                }
            )
            XposedBridge.log("OpenCards: hook installed on NfcService.applyScreenState")
        } catch (t: Throwable) {
            XposedBridge.log("OpenCards: hook failed: $t")
        }
    }
}
