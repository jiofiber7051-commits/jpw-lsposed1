private var lastStartSimAuthMs = 0L
private const val START_SIM_AUTH_COOLDOWN_MS = 5_000L

private fun hookSimAuthReactBridge(cl: ClassLoader) {
    try {
        val reactUtilsClass = XposedHelpers.findClass("com.jio.jpss.AndroidReactUtils", cl)
        log("Found AndroidReactUtils for SIM Auth hook")

        // 1. startSimAuth(String userId, String cliList, Promise promise) -> block nahi, sirf guard + log
        reactUtilsClass.declaredMethods.filter { it.name == "startSimAuth" }.forEach { m ->
            XposedBridge.hookMethod(m, object : XC_MethodHook() {
                override fun beforeHookedMethod(p: MethodHookParam) {
                    val userId = p.args.getOrNull(0)?.toString() ?: ""
                    val cliListStr = p.args.getOrNull(1)?.toString() ?: ""
                    val now = System.currentTimeMillis()

                    val isEmptyCli = cliListStr.isBlank() || cliListStr.trim() == "[]"
                    if (isEmptyCli) {
                        log("SIM_HOOK skip empty cliList startSimAuth -> userId=$userId")
                        p.result = null
                        return
                    }

                    if (now - lastStartSimAuthMs < START_SIM_AUTH_COOLDOWN_MS) {
                        log("SIM_HOOK cooldown skip startSimAuth -> userId=$userId")
                        p.result = null
                        return
                    }

                    lastStartSimAuthMs = now
                    log("SIM_HOOK allow startSimAuth -> userId=$userId | cliListLen=${cliListStr.length}")
                }
            })
        }

        // 2. startSMSListener(...) -> block SMS retriever / OTP send
        reactUtilsClass.declaredMethods.filter { it.name == "startSMSListener" }.forEach { m ->
            XposedBridge.hookMethod(m, object : XC_MethodHook() {
                override fun beforeHookedMethod(p: MethodHookParam) {
                    log("SIM_HOOK blocked startSMSListener")
                    p.result = null
                }
            })
        }

        // 3. getSimAuthStatus(String json, Promise promise) -> sirf explicit false status ko true karein
        val hookedPromiseClasses = ConcurrentHashMap.newKeySet<Class<*>>()
        reactUtilsClass.declaredMethods.filter { it.name == "getSimAuthStatus" }.forEach { m ->
            XposedBridge.hookMethod(m, object : XC_MethodHook() {
                override fun beforeHookedMethod(p: MethodHookParam) {
                    val arg0 = p.args.getOrNull(0)
                    val promiseObj = p.args.getOrNull(1)
                    log("SIM_HOOK getSimAuthStatus called -> arg0=$arg0 | promise=${promiseObj?.javaClass?.name}")
                    if (promiseObj != null && hookedPromiseClasses.add(promiseObj.javaClass)) {
                        try {
                            XposedBridge.hookAllMethods(promiseObj.javaClass, "resolve", object : XC_MethodHook() {
                                override fun beforeHookedMethod(rp: MethodHookParam) {
                                    val firstArg = rp.args.firstOrNull() ?: return
                                    val resVal = firstArg.toString()
                                    log("SIM_HOOK getSimAuthStatus resolve -> ${resVal.take(160)}")
                                    if (isFalseSimAuthStatus(resVal)) {
                                        rp.args[0] = """{"status" :"true"}"""
                                        log("SIM_HOOK forced false getSimAuthStatus resolve to true")
                                    }
                                }
                            })
                        } catch (t: Throwable) {
                            log("SIM_HOOK promise hook err: ${t.message}")
                        }
                    }
                }
            })
        }

        // 4. verifyOtpResponse(String response, Context ctx, Promise promise)
        reactUtilsClass.declaredMethods.filter { it.name == "verifyOtpResponse" }.forEach { m ->
            XposedBridge.hookMethod(m, object : XC_MethodHook() {
                override fun beforeHookedMethod(p: MethodHookParam) {
                    val rawResp = p.args.getOrNull(0)?.toString() ?: ""
                    log("SIM_HOOK verifyOtpResponse -> ${rawResp.take(200)}")
                }
            })
        }
    } catch (t: Throwable) {
        log("hookSimAuthReactBridge err: ${t.message}")
    }
}
