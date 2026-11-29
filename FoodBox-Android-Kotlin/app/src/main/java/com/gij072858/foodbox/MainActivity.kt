package com.gij072858.foodbox

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.gij072858.foodbox.core.design.FoodBoxTheme
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.core.service.update.AppUpdater
import com.gij072858.foodbox.feature.shell.AppShell
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val updater by lazy { AppUpdater(this) }
    private var pendingApk: File? = null
    private var updateBusy = false
    private var updateDialog: AlertDialog? = null
    private val allowInstall = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val apk = pendingApk ?: return@registerForActivityResult
        pendingApk = null
        if (packageManager.canRequestPackageInstalls()) {
            runCatching { updater.install(apk) }.onFailure { updateToast("无法打开系统安装界面") }
        } else {
            updateToast("未允许安装更新")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // 三键导航栏也不加系统遮罩，弥散底色铺满
        window.isNavigationBarContrastEnforced = false
        val app = application as FoodBoxApp
        setContent {
            val prefs by app.prefs.prefs.collectAsStateWithLifecycle(initialValue = Prefs())
            FoodBoxTheme(prefs) {
                AppShell(app = app, prefs = prefs)
            }
        }
        if (savedInstanceState == null && !BuildConfig.DEBUG) checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (updateBusy || updateDialog?.isShowing == true) return
        updateBusy = true
        if (manual) updateToast("正在检查更新")
        lifecycleScope.launch {
            try {
                val release = updater.check()
                if (release == null) {
                    if (manual) updateToast("当前已是最新版本")
                } else {
                    updateDialog = AlertDialog.Builder(this@MainActivity)
                        .setTitle("发现新版本 " + release.version)
                        .setMessage(release.notes.take(2000).ifBlank { "下载后由系统确认安装。" })
                        .setNegativeButton("稍后", null)
                        .setPositiveButton("下载更新") { _, _ -> downloadUpdate(release) }
                        .show()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (manual) updateToast("检查更新失败，请稍后重试")
            } finally {
                updateBusy = false
            }
        }
    }

    private fun downloadUpdate(release: AppUpdater.Release) {
        updateBusy = true
        updateToast("正在下载更新")
        lifecycleScope.launch {
            try {
                val apk = updater.download(release)
                if (packageManager.canRequestPackageInstalls()) {
                    updater.install(apk)
                } else {
                    pendingApk = apk
                    allowInstall.launch(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + packageName)),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                updateToast("下载或安装更新失败，请稍后重试")
            } finally {
                updateBusy = false
            }
        }
    }

    private fun updateToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        updateDialog?.dismiss()
        super.onDestroy()
    }
}
