package com.example.widgetblur

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XSharedPreferences
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import de.robv.android.xposed.XC_MethodHook
import java.lang.reflect.Method

class WidgetBlurModule : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "WidgetBlurModule"
        private const val LAUNCHER_PACKAGE = "com.sec.android.app.launcher"
        private const val MODULE_PACKAGE = "com.example.widgetblur"

        @Volatile var enableWidgetBlur: Boolean = true
        @Volatile var blurRadius: Float = 25f
        @Volatile var blurSaturation: Float = 1.0f
        @Volatile var forceEnableOnLowRam: Boolean = true
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != LAUNCHER_PACKAGE) return

        loadSettings()
        XposedBridge.log(
            "$TAG: Hooking $LAUNCHER_PACKAGE (enabled=$enableWidgetBlur, " +
                "radius=$blurRadius, saturation=$blurSaturation, forceLowRam=$forceEnableOnLowRam)"
        )

        try {
            hookLauncherFeatureChecks(lpparam.classLoader)
            hookLowRamCheck(lpparam.classLoader)
            hookBackgroundBlurDrawable(lpparam.classLoader)
            hookWidgetBlurControllers(lpparam.classLoader)
            hookSystemPropertyChecks(lpparam.classLoader)
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Top-level hook error: ${t.message}")
            XposedBridge.log(t)
        }
    }

    private fun loadSettings() {
        try {
            val prefs = XSharedPreferences(MODULE_PACKAGE, WidgetBlurSettings.PREFS_NAME)
            prefs.reload()
            enableWidgetBlur = prefs.getBoolean(WidgetBlurSettings.KEY_ENABLED, true)
            blurRadius = prefs.getInt(WidgetBlurSettings.KEY_RADIUS, 25).coerceIn(0, 50).toFloat()
            blurSaturation = prefs.getInt(WidgetBlurSettings.KEY_SATURATION, 100)
                .coerceIn(0, 200) / 100.0f
            forceEnableOnLowRam = prefs.getBoolean(WidgetBlurSettings.KEY_FORCE_LOW_RAM, true)
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Could not read module settings; using defaults: ${t.message}")
        }
    }

    private fun hookLauncherFeatureChecks(classLoader: ClassLoader) {
        val classNames = arrayOf(
            "com.sec.android.app.launcher.LauncherAppState",
            "com.sec.android.app.launcher.LauncherConfig",
            "com.sec.android.app.launcher.FeatureFlags",
            "com.sec.android.app.launcher.LauncherFeatureFlags"
        )
        val methodNames = arrayOf(
            "isWidgetBlurEnabled",
            "isBlurEnabled",
            "supportWidgetBlur",
            "isWidgetBlurSupported",
            "getWidgetBlurEnabled"
        )

        for (className in classNames) {
            val clazz = try {
                classLoader.loadClass(className)
            } catch (_: Throwable) {
                continue
            }

            for (methodName in methodNames) {
                hookAll(clazz, methodName) { param ->
                    if (enableWidgetBlur) {
                        param.result = true
                        XposedBridge.log("$TAG: Forced $className.$methodName = true")
                    }
                }
            }
        }
    }

    private fun hookLowRamCheck(classLoader: ClassLoader) {
        if (!forceEnableOnLowRam) return

        // Launcher process only: do not change the result for other applications.
        try {
            val activityManager = classLoader.loadClass("android.app.ActivityManager")
            hookAll(activityManager, "isLowRamDevice") { param ->
                param.result = false
                XposedBridge.log("$TAG: Forced ActivityManager.isLowRamDevice = false")
            }
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: ActivityManager low-RAM hook unavailable: ${t.message}")
        }

        val classNames = arrayOf(
            "com.sec.android.app.launcher.LauncherAppState",
            "com.sec.android.app.launcher.LauncherConfig",
            "com.sec.android.app.launcher.FeatureFlags"
        )
        for (className in classNames) {
            try {
                val clazz = classLoader.loadClass(className)
                hookAll(clazz, "isLowRamDevice") { param -> param.result = false }
            } catch (_: Throwable) {
                // The class is not present in every launcher version.
            }
        }
    }

    private fun hookBackgroundBlurDrawable(classLoader: ClassLoader) {
        val clazz = try {
            classLoader.loadClass("android.graphics.drawable.BackgroundBlurDrawable")
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: BackgroundBlurDrawable not found: ${t.message}")
            return
        }

        // Samsung/AOSP builds may expose the radius setter as either int or float.
        hookNumericSetter(clazz, "setBlurRadius")
        hookNumericSetter(clazz, "setRadius")

        hookAllBefore(clazz, "setSaturation") { param ->
            if (param.args.isNotEmpty() && blurSaturation != 1.0f) {
                param.args[0] = blurSaturation
            }
        }

        // Some variants expose a ColorFilter hook instead of a saturation setter.
        hookAllBefore(clazz, "setColorFilter") { param ->
            if (param.args.isNotEmpty() && blurSaturation != 1.0f) {
                val matrix = ColorMatrix().apply { setSaturation(blurSaturation) }
                param.args[0] = ColorMatrixColorFilter(matrix)
            }
        }

        XposedBridge.log("$TAG: Inspected BackgroundBlurDrawable hooks")
    }

    private fun hookNumericSetter(clazz: Class<*>, methodName: String) {
        val methods = try {
            clazz.declaredMethods.filter {
                it.name == methodName && it.parameterTypes.size == 1 &&
                    (it.parameterTypes[0] == Int::class.javaPrimitiveType ||
                        it.parameterTypes[0] == Float::class.javaPrimitiveType)
            }
        } catch (_: Throwable) {
            emptyList<Method>()
        }

        for (method in methods) {
            try {
                XposedBridge.hookMethod(method, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (!enableWidgetBlur || blurRadius <= 0f) return
                        param.args[0] = when (method.parameterTypes[0]) {
                            Int::class.javaPrimitiveType -> blurRadius.toInt()
                            else -> blurRadius
                        }
                    }
                })
                XposedBridge.log("$TAG: Hooked ${clazz.name}.$methodName(${method.parameterTypes[0].simpleName})")
            } catch (t: Throwable) {
                XposedBridge.log("$TAG: Could not hook $methodName: ${t.message}")
            }
        }
    }

    private fun hookWidgetBlurControllers(classLoader: ClassLoader) {
        val classNames = arrayOf(
            "com.sec.android.app.launcher.widget.WidgetBlurController",
            "com.sec.android.app.launcher.widget.WidgetBlurHelper",
            "com.sec.android.app.launcher.WidgetBlurManager",
            "com.samsung.android.widget.WidgetBlurController"
        )

        for (className in classNames) {
            val clazz = try {
                classLoader.loadClass(className)
            } catch (_: Throwable) {
                continue
            }

            for (methodName in arrayOf("isEnabled", "isBlurEnabled", "getEnabled", "shouldApplyBlur")) {
                hookAll(clazz, methodName) { param ->
                    if (enableWidgetBlur) {
                        param.result = true
                        XposedBridge.log("$TAG: Forced $className.$methodName = true")
                    }
                }
            }

            for (methodName in arrayOf("getBlurRadius", "getRadius", "getBlurStrength")) {
                hookAll(clazz, methodName) { param ->
                    if (blurRadius <= 0f) return@hookAll
                    val returnType = (param.method as? Method)?.returnType
                    param.result = when (returnType) {
                        Int::class.javaPrimitiveType, Int::class.javaObjectType -> blurRadius.toInt()
                        else -> blurRadius
                    }
                }
            }

            XposedBridge.log("$TAG: Found candidate widget blur class $className")
        }
    }

    private fun hookSystemPropertyChecks(classLoader: ClassLoader) {
        try {
            val properties = classLoader.loadClass("android.os.SystemProperties")

            XposedHelpers.findAndHookMethod(
                properties,
                "getBoolean",
                String::class.java,
                Boolean::class.javaPrimitiveType!!,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (!forceEnableOnLowRam) return
                        val key = param.args[0] as? String ?: return
                        val normalized = key.lowercase()
                        if (normalized.contains("low_ram") || normalized.contains("low.ram") ||
                            normalized.contains("disable_blur")) {
                            param.result = false
                            XposedBridge.log("$TAG: Overrode SystemProperties.getBoolean($key) = false")
                        }
                    }
                }
            )
            XposedBridge.log("$TAG: Hooked SystemProperties.getBoolean")
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: SystemProperties hook unavailable: ${t.message}")
        }
    }

    private inline fun hookAllBefore(
        clazz: Class<*>,
        methodName: String,
        crossinline callback: (XC_MethodHook.MethodHookParam) -> Unit
    ) {
        try {
            val hooked = XposedBridge.hookAllMethods(clazz, methodName, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    callback(param)
                }
            })
            if (hooked.isNotEmpty()) {
                XposedBridge.log("$TAG: Hooked-before ${clazz.name}.$methodName (${hooked.size})")
            }
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Hook error ${clazz.name}.$methodName: ${t.message}")
        }
    }

    private inline fun hookAll(
        clazz: Class<*>,
        methodName: String,
        crossinline callback: (XC_MethodHook.MethodHookParam) -> Unit
    ) {
        try {
            val hooked = XposedBridge.hookAllMethods(clazz, methodName, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    callback(param)
                }
            })
            if (hooked.isNotEmpty()) {
                XposedBridge.log("$TAG: Hooked ${clazz.name}.$methodName (${hooked.size})")
            }
        } catch (t: Throwable) {
            XposedBridge.log("$TAG: Hook error ${clazz.name}.$methodName: ${t.message}")
        }
    }
}
