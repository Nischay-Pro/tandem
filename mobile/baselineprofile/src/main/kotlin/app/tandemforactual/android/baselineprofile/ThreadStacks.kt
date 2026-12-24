package app.tandemforactual.android.baselineprofile

import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import java.io.File

/**
 * Writes every thread stack of the app to [file], with each command tried and what it printed. The shell cannot signal
 * another app, so the emulator's su comes first, then a rooted adb, then the traces of the system's last ANR.
 */
internal fun UiDevice.saveAppStacks(file: File) {
    val pid = shell("pidof ${Tandem.packageName}").trim().substringBefore(' ')
    file.writeText(if (pid.isEmpty()) "${Tandem.packageName} was not running.\n" else appStacks(pid))
}

private fun UiDevice.appStacks(pid: String): String {
    val report = StringBuilder()

    fun attempt(command: String): Boolean {
        val output = shell(command)
        report.appendLine("$ $command")
        report.appendLine(output.ifBlank { "(no output)" })
        report.appendLine()
        return "----- pid $pid " in output
    }
    val dump = "timeout $STACK_DUMP_TIMEOUT_SECONDS debuggerd -j $pid"
    if (!attempt("su 0 $dump") && !attempt(dump)) {
        attempt("su 0 kill -3 $pid")
        attempt("kill -3 $pid")
        Thread.sleep(SIGQUIT_SETTLE_MS)
        attempt("timeout $STACK_DUMP_TIMEOUT_SECONDS dumpsys activity lastanr-traces")
    }
    attempt("su 0 timeout $STACK_DUMP_TIMEOUT_SECONDS debuggerd $pid")
    attempt("su 0 sh -c 'for t in /proc/$pid/task/*; do echo \$t \$(cat \$t/comm) \$(cat \$t/wchan) \$(cut -d\" \" -f3 \$t/stat); done'")
    attempt("dumpsys gfxinfo ${Tandem.packageName} framestats")
    attempt("dumpsys window windows")
    attempt("dumpsys SurfaceFlinger")
    attempt("getprop ro.kernel.qemu.gles; getprop ro.hardware.egl; getprop ro.boot.qemu.gltransport.name")
    attempt("logcat -d -v threadtime -t $APP_LOG_LINES --pid=$pid")
    return report.toString()
}

/** Runs a command as the shell user and returns what it printed, errors included where the platform separates them. */
private fun UiDevice.shell(command: String): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return executeShellCommand(command)
    val automation = InstrumentationRegistry.getInstrumentation().getUiAutomation(Configurator.getInstance().uiAutomationFlags)
    val (output, input, errors) = automation.executeShellCommandRwe(command)
    input.close()
    val printed = ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { it.readText() }
    return printed + ParcelFileDescriptor.AutoCloseInputStream(errors).bufferedReader().use { it.readText() }
}
