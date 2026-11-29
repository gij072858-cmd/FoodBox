package com.gij072858.foodbox.feature.m3

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gij072858.foodbox.BuildConfig
import com.gij072858.foodbox.MainActivity
import com.gij072858.foodbox.core.design.*
import com.gij072858.foodbox.core.domain.Prefs
import com.gij072858.foodbox.core.data.secret.SecretKeyName
import com.gij072858.foodbox.core.service.backup.BackupManager
import com.gij072858.foodbox.feature.shell.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

@Composable fun SettingsScreen(vm: M3ViewModel, prefs: Prefs, actions: PrefActions, back: () -> Unit, open: (String) -> Unit, probe: () -> Unit) {
    val overlay = LocalOverlay.current
    val activity = LocalContext.current as? MainActivity
    var working by remember { mutableStateOf(false) }
    var aiReady by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        aiReady = !vm.app.secrets.get(SecretKeyName.DeepSeekApiKey).isNullOrBlank()
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if(uri != null && !working) {
        working = true; vm.action { try {
            val snapshot = vm.app.backups.export()
            withContext(Dispatchers.IO) { val stream = requireNotNull(vm.app.contentResolver.openOutputStream(uri,"wt")) { "无法打开导出文件" }; stream.use { it.write(snapshot.toString().toByteArray()) } }
            vm.notify("已导出备份")
        } finally { working = false } }
    } }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if(uri != null && !working) {
        working = true; vm.action { try {
            val snap = withContext(Dispatchers.IO) { requireNotNull(vm.app.contentResolver.openInputStream(uri)) { "无法读取备份" }.use { input ->
                val bytes = input.readNBytes(64 * 1024 * 1024 + 1)
                require(bytes.size <= 64 * 1024 * 1024) { "备份文件过大" }; BackupManager.decode(bytes.decodeToString())
            } }
            val tables = snap["tables"]!!.jsonObject
            val recipes = tables["recipes"]?.jsonArray?.size ?: 0
            val items = tables["items"]?.jsonArray?.size ?: 0
            overlay.ask(ConfirmRequest("覆盖当前数据？","导入",true,"$recipes 道菜 · $items 样食材\n导入前自动保存快照，照片不迁移。") {
                vm.action { working = true; try { vm.app.backups.restore(snap); vm.notify("导入完成，原数据已备份") } finally { working = false } }
            })
        } finally { working = false } }
    } }
    fun ready(state: Boolean?) = when (state) { true -> "已配置"; false -> "未配置"; null -> "" }
    SubPage("设置", back) {
        item("look") {
            Spacer(Modifier.height(16.dp))
            GlassSection(title = "外观") {
                ChoiceRow("深浅色", listOf("跟随系统", "浅色", "深色"), prefs.theme.ordinal, actions.setTheme)
            }
        }
        item("kitchen") {
            Spacer(Modifier.height(16.dp))
            GlassSection(title = "厨房") {
                ToggleRow("关闭仓库", prefs.pantryOff, actions.setPantryOff); HairlineDivider()
                ActionRow("身体档案") { open("body") }; HairlineDivider()
                ActionRow("同桌成员") { open("members") }; HairlineDivider()
                ActionRow("重做首次引导") { open("onboarding") }
            }
        }
        item("keys") {
            Spacer(Modifier.height(16.dp))
            GlassSection(title = "AI") {
                ActionRow("DeepSeek", ready(aiReady)) { open("ai") }
            }
        }
        item("backup") {
            Spacer(Modifier.height(16.dp))
            GlassSection(title = "数据备份", hint = if (working) "处理中" else "") {
                ActionRow("导出备份", { export.launch(BackupManager.filename()) }, enabled = !working); HairlineDivider()
                ActionRow("导入备份", { import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, enabled = !working)
            }
        }
        item("about") {
            Spacer(Modifier.height(16.dp))
            GlassSection(title = "关于", hint = "食匣 ${BuildConfig.VERSION_NAME}") {
                if (activity != null) {
                    ActionRow("检查更新") { activity.checkForUpdates() }
                    HairlineDivider()
                }
                ActionRow("开源协议") { open("licenses") }; HairlineDivider()
                ActionRow("验收台", probe)
            }
        }
    }
}

/** 密钥页：DeepSeek。状态卡 → 输入卡 → 主操作 → 说明 */
@Composable fun SecretScreen(vm: M3ViewModel, back: () -> Unit) {
    val key = SecretKeyName.DeepSeekApiKey
    val overlay = LocalOverlay.current
    val context = LocalContext.current
    val colors = LocalFoodBoxColors.current
    var value by remember { mutableStateOf("") }
    var stored by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    LaunchedEffect(key) {
        stored = vm.app.secrets.get(key)?.takeIf { it.isNotBlank() }
        loaded = true
    }
    val configured = stored != null
    val tail = stored?.let { s -> if (s.length > 8) "${s.take(3)} •••• ${s.takeLast(4)}" else "••••" }.orEmpty()
    SubPage("DeepSeek", back, subtitle = "AI 配餐与新菜草案") {
        item("status") {
            Spacer(Modifier.height(16.dp))
            GlassSection {
                Spacer(Modifier.height(4.dp))
                FoodText(if (!loaded) " " else if (configured) "已配置" else "未配置", TypeLevel.Headline,
                    color = if (configured) colors.ink else colors.inkMuted)
                FoodText(
                    if (configured) tail else "填入 API Key 后即可开启 AI 配餐",
                    TypeLevel.Meta, color = colors.inkMuted, maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        item("input") {
            Spacer(Modifier.height(16.dp))
            GlassSection(title = if (configured) "更换" else "API Key") {
                InputBox(value, { value = it.trim() }, "sk-...", Modifier.fillMaxWidth(), masked = true)
                Spacer(Modifier.height(12.dp))
                SolidButton("保存", {
                    vm.action { vm.app.secrets.set(key, value); stored = value; value = ""; vm.notify("已保存") }
                }, enabled = value.isNotBlank() && !testing)
                Spacer(Modifier.height(4.dp))
            }
        }
        if (configured) item("actions") {
            Spacer(Modifier.height(16.dp))
            GlassSection {
                ActionRow(if (testing) "测试中" else "测试连接", {
                    testing = true
                    vm.action { try { vm.app.ai.ping(); vm.notify("连接成功") } finally { testing = false } }
                }, enabled = !testing)
                HairlineDivider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = RowHeight).springClickable(enabled = !testing) {
                        overlay.ask(ConfirmRequest("清除已保存的密钥？", "清除", true,
                            "清除后 AI 配餐将改用本地策略。") {
                            vm.action { vm.app.secrets.delete(key); stored = null; value = ""; vm.notify("已清除") }
                        })
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) { FoodText("清除", TypeLevel.Body, color = colors.danger) }
            }
        }
        item("help") {
            Spacer(Modifier.height(16.dp))
            GlassSection {
                ActionRow("获取 API Key") {
                    if (!openExternal(context, "https://platform.deepseek.com/api_keys"))
                        vm.notify("没有可打开链接的应用")
                }
            }
            Spacer(Modifier.height(12.dp))
            FoodText("密钥仅加密保存在本机，不随备份导出。", TypeLevel.Meta, color = colors.inkMuted)
        }
    }
}
