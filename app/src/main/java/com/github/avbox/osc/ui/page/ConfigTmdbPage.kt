package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.R
import com.github.avbox.osc.api.MdbListApi
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.SettingsTestButton
import com.github.avbox.osc.ui.components.SettingsTextFieldRow
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val SectionSpacing = 28.dp

private val CardContentPadding = 20.dp

private val FieldVerticalPadding = 4.dp

private val TestButtonSpacing = 12.dp

@Composable
fun ConfigTmdbScreen(
    state: ConfigTmdbState,
    actions: ConfigTmdbActions,
    testing: TmdbTest,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 24.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(SectionSpacing),
    ) {
        SettingsGroup(title = null) {
            SettingsCard(SettingsCardPosition.SINGLE) {
                SettingsSwitchRow(
                    title = stringResource(R.string.tmdb_enable),
                    leadingIconRes = if (state.enabled) {
                        R.drawable.ic_config_tmdb_on
                    } else {
                        R.drawable.ic_config_tmdb_off
                    },
                    checked = state.enabled,
                    onCheckedChange = actions.setEnabled,
                )
            }
        }
        SettingsGroup(title = null) {
            SettingsCard(SettingsCardPosition.FIRST) {
                TmdbTextField(
                    label = stringResource(R.string.tmdb_api_key),
                    value = state.apiKey,
                    onValueChange = actions.setApiKey,
                    masked = true,
                    clearable = true,
                )
            }
            SettingsCard(SettingsCardPosition.MIDDLE) {
                TmdbTextField(
                    label = stringResource(R.string.tmdb_api_base),
                    value = state.apiBase,
                    onValueChange = actions.setApiBase,
                    placeholder = stringResource(R.string.tmdb_field_optional),
                    errorText = if (state.apiBaseError) {
                        stringResource(R.string.tmdb_api_base_invalid)
                    } else {
                        null
                    },
                    onFocusLost = actions.commitApiBase,
                )
            }
            SettingsCard(SettingsCardPosition.MIDDLE) {
                TmdbTextField(
                    label = stringResource(R.string.tmdb_image_base),
                    value = state.imageBase,
                    onValueChange = actions.setImageBase,
                    placeholder = stringResource(R.string.tmdb_field_optional),
                    errorText = if (state.imageBaseError) {
                        stringResource(R.string.tmdb_api_base_invalid)
                    } else {
                        null
                    },
                    onFocusLost = actions.commitImageBase,
                )
            }
            SettingsCard(SettingsCardPosition.LAST) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CardContentPadding, vertical = TestButtonSpacing),
                    horizontalArrangement = Arrangement.spacedBy(TestButtonSpacing),
                ) {
                    SettingsTestButton(
                        text = stringResource(
                            if (testing == TmdbTest.Api) R.string.tmdb_test_running else R.string.tmdb_test_api,
                        ),
                        onClick = actions.testApi,
                        loading = testing == TmdbTest.Api,
                        modifier = Modifier.weight(1f),
                    )
                    SettingsTestButton(
                        text = stringResource(
                            if (testing == TmdbTest.Image) R.string.tmdb_test_running else R.string.tmdb_test_image,
                        ),
                        onClick = actions.testImage,
                        loading = testing == TmdbTest.Image,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // 评分状态提示：豆瓣无 key 独立显示；IMDb/TMDB/烂番茄等需要
        // TMDB 开关打开+填 TMDB key（拿 tmdb id）且填 MDBList key，三样缺一不出
        val ratingHint = when {
            !state.enabled -> R.string.rating_hint_tmdb_off
            state.apiKey.isBlank() -> R.string.rating_hint_tmdb_key_missing
            state.mdblistApiKey.isBlank() -> R.string.rating_hint_mdb_key_missing
            else -> R.string.rating_hint_ready
        }
        Text(
            text = stringResource(ratingHint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        // MDBList 最近一次请求结果：key 无效/额度用完/连不上直接说清，
        // 附剩余额度（响应头）与上次请求时间，不用用户猜为什么评分不全。
        // 状态绑当前 key：换了新 key 不显示旧 key 的错误/额度。
        var mdbStatusTick by remember { mutableStateOf(0) }
        if (state.mdblistApiKey.isNotBlank()) {
            val lastError = remember(state.mdblistApiKey, mdbStatusTick) {
                MdbListApi.lastErrorFor(state.mdblistApiKey)
            }
            val remaining = remember(state.mdblistApiKey, mdbStatusTick) {
                MdbListApi.lastRemaining(state.mdblistApiKey)
            }
            val lastRequestAt = remember(state.mdblistApiKey, mdbStatusTick) {
                MdbListApi.lastRequestAt(state.mdblistApiKey)
            }
            val statusText = when (lastError?.first) {
                MdbListApi.ERR_INVALID_KEY -> "MDBList 上次请求：key 无效，请检查下面填的 key"
                MdbListApi.ERR_RATE_LIMIT -> "MDBList 上次请求：今日额度已用完，北京时间早上 8 点重置"
                MdbListApi.ERR_NOT_FOUND -> "MDBList 上次请求：没查到那部片（key 本身没问题）"
                MdbListApi.ERR_PROXY -> "MDBList 上次请求：代理返回错误，检查下面填的代理地址"
                MdbListApi.ERR_PROXY_DNS -> "MDBList 上次请求：代理域名解析失败，检查代理地址或切换 VPN"
                MdbListApi.ERR_PROXY_TIMEOUT -> "MDBList 上次请求：连接代理超时，切换 VPN 或换个网络再试"
                MdbListApi.ERR_PROXY_RESET -> "MDBList 上次请求：连接代理被重置，多半代理域名被当前网络拦了，切换 VPN 或换代理"
                MdbListApi.ERR_DNS -> "MDBList 上次请求：域名解析失败（DNS 问题），切换 VPN 或换个网络再试"
                MdbListApi.ERR_TIMEOUT -> "MDBList 上次请求：连接超时，切换 VPN 或换个网络再试（直连不通可填代理）"
                MdbListApi.ERR_RESET -> "MDBList 上次请求：连接被重置，多半被网络拦了，切换 VPN 或填代理"
                MdbListApi.ERR_NETWORK, MdbListApi.ERR_HTTP -> "MDBList 上次请求：连不上，检查网络/VPN（直连不通可填代理）"
                else -> null
            }
            val quotaText = remaining?.let { "MDBList 今日剩余额度约 $it 次" }
            val requestText = lastRequestAt?.let {
                "MDBList 上次请求时间：" +
                    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(it))
            }
            listOfNotNull(statusText, quotaText, requestText).forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        // MDBList 代理地址：本地状态+KV 直存（不走 ViewModel），失焦/测试前提交规范化；
        // 换代理清旧负缓存/熔断状态，新代理立刻能查。未填直连 api.mdblist.com。
        var mdbProxy by remember { mutableStateOf(KV.get(KVKeys.MDBLIST_API_BASE, "")) }
        var mdbProxyError by remember { mutableStateOf(false) }
        fun commitMdbProxy() {
            val normalized = MdbListApi.normalizeProxyBase(mdbProxy)
            mdbProxy = normalized
            mdbProxyError = !MdbListApi.isValidProxyBase(normalized)
            KV.put(KVKeys.MDBLIST_API_BASE, normalized)
            MdbListApi.noteProxyChanged(state.mdblistApiKey)
            mdbStatusTick++
        }
        SettingsGroup(title = null) {
            SettingsCard(SettingsCardPosition.FIRST) {
                TmdbTextField(
                    label = stringResource(R.string.mdblist_api_key),
                    value = state.mdblistApiKey,
                    onValueChange = { value ->
                        actions.setMdbListApiKey(value)
                        // key 一变就清旧 key 的负缓存/错误/额度状态，新 key 立刻能查
                        MdbListApi.noteApiKeyChanged(value)
                        mdbStatusTick++
                    },
                    placeholder = stringResource(R.string.mdblist_api_key_hint),
                    masked = true,
                    clearable = true,
                )
            }
            SettingsCard(SettingsCardPosition.MIDDLE) {
                Column {
                    TmdbTextField(
                        label = stringResource(R.string.mdblist_api_base),
                        value = mdbProxy,
                        onValueChange = { value ->
                            mdbProxy = value
                            mdbProxyError = false
                        },
                        placeholder = stringResource(R.string.tmdb_field_optional),
                        errorText = if (mdbProxyError) {
                            stringResource(R.string.tmdb_api_base_invalid)
                        } else {
                            null
                        },
                        clearable = true,
                        onFocusLost = { commitMdbProxy() },
                    )
                    Text(
                        text = stringResource(R.string.mdblist_api_base_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = CardContentPadding,
                            vertical = FieldVerticalPadding,
                        ),
                    )
                }
            }
            SettingsCard(SettingsCardPosition.LAST) {
                val scope = rememberCoroutineScope()
                var testingMdb by remember { mutableStateOf(false) }
                var mdbTestResult by remember(state.mdblistApiKey, mdbProxy) {
                    mutableStateOf<String?>(null)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = CardContentPadding, vertical = TestButtonSpacing),
                    verticalArrangement = Arrangement.spacedBy(TestButtonSpacing),
                ) {
                    SettingsTestButton(
                        text = if (testingMdb) {
                            "MDBList 测试中…"
                        } else {
                            "测试 MDBList key（耗 1 次额度）"
                        },
                        onClick = {
                            if (!testingMdb && state.mdblistApiKey.isNotBlank()) {
                                // 先提交代理地址，免得刚填完没失焦就点测试还走旧地址
                                commitMdbProxy()
                                testingMdb = true
                                mdbTestResult = null
                                scope.launch {
                                    val result = MdbListApi.testKey(state.mdblistApiKey)
                                    mdbTestResult = when (result.error) {
                                        null -> {
                                            val remaining =
                                                MdbListApi.lastRemaining(state.mdblistApiKey)
                                            if (remaining != null) {
                                                "MDBList key 可用，今日剩余额度约 $remaining 次"
                                            } else {
                                                "MDBList key 可用"
                                            }
                                        }
                                        MdbListApi.ERR_INVALID_KEY ->
                                            "MDBList key 无效，请检查填的 key"
                                        MdbListApi.ERR_RATE_LIMIT ->
                                            "MDBList 今日额度已用完，北京时间早上 8 点重置"
                                        MdbListApi.ERR_NO_KEY -> "先填 MDBList key 再测试"
                                        MdbListApi.ERR_PROXY ->
                                            "代理返回错误，检查代理地址（key 没问题）"
                                        MdbListApi.ERR_PROXY_DNS ->
                                            "代理域名解析失败（key 没问题）：检查代理地址，或切换 VPN 再试"
                                        MdbListApi.ERR_PROXY_TIMEOUT ->
                                            "连接代理超时（key 没问题）：切换 VPN 或换个网络再试"
                                        MdbListApi.ERR_PROXY_RESET ->
                                            "连接代理被重置（key 没问题）：多半代理域名被当前网络拦了，切换 VPN 或换代理"
                                        MdbListApi.ERR_HTTP ->
                                            "MDBList 返回错误，稍后再试"
                                        MdbListApi.ERR_DNS ->
                                            "域名解析失败（DNS 问题，key 没问题）：切换 VPN 或换个网络再试"
                                        MdbListApi.ERR_TIMEOUT ->
                                            "连接 MDBList 超时（key 没问题）：切换 VPN、换个网络，或填代理再试"
                                        MdbListApi.ERR_RESET ->
                                            "连接被重置（key 没问题）：多半被当前网络拦了，切换 VPN 或填代理"
                                        else -> "MDBList 连不上，检查网络/VPN 后再试（直连不通可填代理）"
                                    }
                                    testingMdb = false
                                    mdbStatusTick++
                                }
                            } else if (state.mdblistApiKey.isBlank()) {
                                mdbTestResult = "先填 MDBList key 再测试"
                            }
                        },
                        loading = testingMdb,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    mdbTestResult?.let { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TmdbTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String? = null,
    errorText: String? = null,
    masked: Boolean = false,
    clearable: Boolean = false,
    onFocusLost: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    SettingsTextFieldRow(
        label = label,
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .padding(horizontal = CardContentPadding, vertical = FieldVerticalPadding)
            .onFocusChanged { focusState ->
                if (focused && !focusState.isFocused) onFocusLost()
                focused = focusState.isFocused
            },
        placeholder = placeholder,
        masked = masked,
        clearable = clearable,
        errorText = errorText,
    )
}
