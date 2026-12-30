// SPDX-License-Identifier: AGPL-3.0-or-later
package de.robv.android.xposed;

public class XposedHelpers {
    public static Class<?> findClass(String className, ClassLoader cl) {
        return null;
    }

    public static void findAndHookMethod(String className, ClassLoader cl,
                                         String methodName, Object... parameterTypesAndCallback) {
    }

    public static XC_MethodHook.Unhook findAndHookMethod(Class<?> clazz, String methodName,
                                                         Object... parameterTypesAndCallback) {
        return null;
    }

    public static Object callStaticMethod(Class<?> clazz, String methodName, Object... args) {
        return null;
    }
}
