package io.github.onear233.misans.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class ModuleEnvironment(
    val rootGranted: Boolean = false,
    val rootFramework: String = "未授权",
    val moduleInstalled: Boolean = false,
    val moduleDisabled: Boolean = false,
    val moduleVersion: String = "",
    val configSource: String = "默认配置",
    val activeConfig: WeightConfig = WeightConfig.DEFAULT,
    val previewFontFile: File? = null,
    val errorMessage: String? = null,
)

class RootRepository {

    companion object {
        const val MODULE_ID = "misans_los24"
        const val MODULE_DIR = "/data/adb/modules/$MODULE_ID"
        const val MODULE_PROP = "$MODULE_DIR/module.prop"
        const val MODULE_CONF = "$MODULE_DIR/weight.conf"
        const val PERSISTENT_CONF = "/data/adb/misans_weight.conf"
        const val SYSTEM_FONT = "/system/fonts/MiSansVF.ttf"
        const val MODULE_FONT = "$MODULE_DIR/system/fonts/MiSansVF.ttf"

        private val SU_CANDIDATES = listOf(
            "su",
            "/system/bin/su",
            "/data/adb/ap/bin/su",
            "/data/adb/ksu/bin/su",
            "/sbin/su",
        )
    }

    private data class ShellResult(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
    ) {
        val isSuccess: Boolean get() = exitCode == 0
    }

    private var cachedSuBinary: String? = null

    private fun resolveSu(): String {
        cachedSuBinary?.let { return it }
        for (candidate in SU_CANDIDATES) {
            if (candidate == "su" || File(candidate).canExecute()) {
                val test = runRaw(listOf(candidate, "-c", "id -u"), timeoutSec = 5)
                if (test.isSuccess && test.stdout.trim() == "0") {
                    cachedSuBinary = candidate
                    return candidate
                }
            }
        }
        return "su"
    }

    private fun runRaw(cmd: List<String>, timeoutSec: Long = 10): ShellResult = try {
        val process = ProcessBuilder(cmd).start()
        val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            ShellResult(-1, "", "Command timed out")
        } else {
            val out = process.inputStream.bufferedReader().use { it.readText() }
            val err = process.errorStream.bufferedReader().use { it.readText() }
            ShellResult(process.exitValue(), out, err)
        }
    } catch (e: Exception) {
        ShellResult(-1, "", e.message ?: "Execution failed")
    }

    private fun runSu(script: String, timeoutSec: Long = 10): ShellResult {
        val su = resolveSu()
        return runRaw(listOf(su, "-c", script), timeoutSec)
    }

    suspend fun inspectEnvironment(cacheDir: File): ModuleEnvironment = withContext(Dispatchers.IO) {
        cachedSuBinary = null
        val idRes = runSu("id -u")
        val rootGranted = idRes.isSuccess && idRes.stdout.trim() == "0"

        val directSystemFont = File(SYSTEM_FONT).takeIf { it.isFile && it.canRead() && it.length() > 0L }

        if (!rootGranted) {
            return@withContext ModuleEnvironment(
                rootGranted = false,
                rootFramework = "未获取 Root 权限",
                previewFontFile = directSystemFont,
                errorMessage = "请在 APatch Manager → 超级用户 中为本应用授予 Root 权限",
            )
        }

        val probeScript = """
            if [ -d /data/adb/ap ]; then
                echo "FW=APatch"
            elif [ -d /data/adb/ksu ]; then
                echo "FW=KernelSU"
            elif [ -d /data/adb/magisk ]; then
                echo "FW=Magisk"
            else
                echo "FW=Root"
            fi
            if [ -f "$MODULE_PROP" ]; then
                echo "INSTALLED=1"
                ver=${'$'}(grep '^version=' "$MODULE_PROP" | head -n 1 | cut -d'=' -f2-)
                echo "VERSION=${'$'}ver"
            else
                echo "INSTALLED=0"
            fi
            if [ -f "$MODULE_DIR/disable" ]; then
                echo "DISABLED=1"
            else
                echo "DISABLED=0"
            fi
            if [ -f "$PERSISTENT_CONF" ]; then
                echo "CONF_SRC=$PERSISTENT_CONF"
            elif [ -f "$MODULE_CONF" ]; then
                echo "CONF_SRC=$MODULE_CONF"
            else
                echo "CONF_SRC=DEFAULT"
            fi
        """.trimIndent()

        val probe = runSu(probeScript)
        val kv = mutableMapOf<String, String>()
        probe.stdout.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                kv[line.substring(0, idx).trim()] = line.substring(idx + 1).trim()
            }
        }

        val framework = kv["FW"] ?: "APatch"
        val installed = kv["INSTALLED"] == "1"
        val disabled = kv["DISABLED"] == "1"
        val version = kv["VERSION"].orEmpty()
        val confSrc = kv["CONF_SRC"] ?: "DEFAULT"

        // Load effective weight configuration in same precedence order as patch_fonts.sh
        var config = WeightConfig.DEFAULT
        if (installed) {
            val modConfRes = runSu("[ -f \"$MODULE_CONF\" ] && cat \"$MODULE_CONF\"")
            if (modConfRes.isSuccess && modConfRes.stdout.isNotBlank()) {
                config = WeightConfig.parse(modConfRes.stdout, config)
            }
        }
        val persistConfRes = runSu("[ -f \"$PERSISTENT_CONF\" ] && cat \"$PERSISTENT_CONF\"")
        if (persistConfRes.isSuccess && persistConfRes.stdout.isNotBlank()) {
            config = WeightConfig.parse(persistConfRes.stdout, config)
        }

        // Resolve live preview font file (system font first, else copy from module dir to app cache)
        val previewFont = directSystemFont ?: prepareCachedPreviewFont(cacheDir)

        ModuleEnvironment(
            rootGranted = true,
            rootFramework = framework,
            moduleInstalled = installed,
            moduleDisabled = disabled,
            moduleVersion = version,
            configSource = when (confSrc) {
                PERSISTENT_CONF -> "用户持久配置 ($PERSISTENT_CONF)"
                MODULE_CONF -> "模块默认配置 ($MODULE_CONF)"
                else -> "内置默认曲线"
            },
            activeConfig = config,
            previewFontFile = previewFont,
            errorMessage = null,
        )
    }

    private fun prepareCachedPreviewFont(cacheDir: File): File? {
        val cached = File(cacheDir, "MiSansVF.ttf")
        if (cached.isFile && cached.canRead() && cached.length() > 1_000_000L) {
            return cached
        }
        val targetPath = cached.absolutePath.replace("\"", "\\\"")
        val res = runSu(
            """
            if [ -f "$MODULE_FONT" ]; then
                cp -f "$MODULE_FONT" "$targetPath" && chmod 0644 "$targetPath"
            else
                exit 1
            fi
            """.trimIndent(),
            timeoutSec = 15,
        )
        return cached.takeIf { res.isSuccess && it.isFile && it.canRead() && it.length() > 0L }
    }

    suspend fun saveConfig(config: WeightConfig): Result<Unit> = withContext(Dispatchers.IO) {
        val script = buildString {
            appendLine("set -e")
            appendLine("mkdir -p /data/adb")
            append("printf '%s\\n' ")
            append("'# MiSans VF weight config (wght 150..700)' ")
            append("'# Generated by MiSans Weight Controller' ")
            append("'W100=${config.w100}' ")
            append("'W200=${config.w200}' ")
            append("'W300=${config.w300}' ")
            append("'W400=${config.w400}' ")
            append("'W500=${config.w500}' ")
            append("'W600=${config.w600}' ")
            append("'W700=${config.w700}' ")
            append("'W800=${config.w800}' ")
            append("'W900=${config.w900}' ")
            appendLine("> \"${PERSISTENT_CONF}.tmp\"")
            appendLine("chmod 0644 \"${PERSISTENT_CONF}.tmp\"")
            appendLine("mv -f \"${PERSISTENT_CONF}.tmp\" \"$PERSISTENT_CONF\"")
            appendLine("if [ -d \"$MODULE_DIR\" ]; then")
            appendLine("    cp -f \"$PERSISTENT_CONF\" \"${MODULE_CONF}.tmp\"")
            appendLine("    chmod 0644 \"${MODULE_CONF}.tmp\"")
            appendLine("    mv -f \"${MODULE_CONF}.tmp\" \"$MODULE_CONF\"")
            appendLine("    rm -rf \"$MODULE_DIR/.cache\"")
            appendLine("fi")
        }

        val res = runSu(script)
        if (res.isSuccess) {
            Result.success(Unit)
        } else {
            val detail = res.stderr.ifBlank { res.stdout }.ifBlank { "exit=${res.exitCode}" }
            Result.failure(IllegalStateException("写入配置失败: $detail"))
        }
    }

    suspend fun rebootDevice(): Result<Unit> = withContext(Dispatchers.IO) {
        val res = runSu("svc power reboot || /system/bin/reboot")
        if (res.isSuccess) {
            Result.success(Unit)
        } else {
            val detail = res.stderr.ifBlank { res.stdout }.ifBlank { "exit=${res.exitCode}" }
            Result.failure(IllegalStateException("重启命令失败: $detail"))
        }
    }
}
