package com.thirtydegreesray.openhub.translation

import android.app.Activity
import android.net.Uri
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Button
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import com.thirtydegreesray.openhub.R
import com.thirtydegreesray.openhub.ui.widget.ScreenDialog
import com.thirtydegreesray.openhub.util.AppOpener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.Executors

/** 按当前 GitHub 账号管理翻译配置，保存配置不会发起网络请求。 */
object TranslationSettingsDialog {
    private val pendingFavoriteWrites = mutableMapOf<String, CompletableDeferred<Unit>>()

    private suspend fun awaitFavoriteWrites(accountId: String) {
        while (true) {
            val pendingWrite = pendingFavoriteWrites[accountId] ?: return
            pendingWrite.await()
        }
    }
    private val executor = Executors.newFixedThreadPool(2)
    private var catalog: CachedTranslationModelCatalog? = null
    private val protocols = listOf(TranslationProtocol.OPENAI_AUTO, TranslationProtocol.OPENAI_CHAT_COMPLETIONS,
        TranslationProtocol.OPENAI_RESPONSES, TranslationProtocol.ANTHROPIC_MESSAGES, TranslationProtocol.GEMINI_NATIVE)

    @JvmStatic
    fun show(activity: Activity) {
        val owner = currentOwner()
        if (owner == null) {
            Toast.makeText(activity, R.string.translation_sign_in_required, Toast.LENGTH_LONG).show()
            return
        }
        val store = AndroidTranslationAccountStore(activity.applicationContext)
        executor.execute {
            val result = runCatching { store.list(owner) }
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed || currentOwner() != owner) return@runOnUiThread
                val accounts = result.getOrElse {
                    Toast.makeText(activity, R.string.translation_storage_error, Toast.LENGTH_LONG).show()
                    return@runOnUiThread
                }
                val labels = accounts.map { account ->
                    val preset = TranslationProviderRegistry.find(account.providerId)
                    val provider = preset?.brandName ?: account.providerId
                    val region = preset?.regions?.firstOrNull { it.id == account.serviceRegionId }?.nativeName ?: account.serviceRegionId
                    "$provider · $region · ${account.modelName}\n${account.baseUrl}"
                } + activity.getString(R.string.translation_add_account)
                ScreenDialog.Builder(activity)
                    .setTitle(R.string.translation_accounts_title)
                    .setItems(labels.toTypedArray()) { _, index ->
                        edit(activity, store, owner, accounts.getOrNull(index))
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun edit(activity: Activity, store: AndroidTranslationAccountStore, owner: String, previous: TranslationAccount?) {
        if (currentOwner() != owner) return
        val knownProviders = TranslationProviderRegistry.providers
        val providers = if (previous != null && knownProviders.none { it.id == previous.providerId }) {
            knownProviders + TranslationProviderPreset(previous.providerId, previous.providerId,
                TranslationProviderCategory.CUSTOM, "provider_generic", "", null, emptyList())
        } else knownProviders
        val layout = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding / 2, padding, 0)
        }
        fun label(text: Int) { layout.addView(TextView(activity).apply { setText(text) }) }
        fun spinner(): Spinner = Spinner(activity).also { layout.addView(it) }
        fun field(text: Int, value: String = "", secret: Boolean = false): EditText {
            label(text)
            return EditText(activity).apply {
                setSingleLine(true)
                inputType = if (secret) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setText(value)
                layout.addView(this)
            }
        }
        fun <T> adapter(items: List<T>) = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, items)

        val initialProvider = providers.indexOfFirst { it.id == previous?.providerId }.takeIf { it >= 0 } ?: 0
        var selectedProvider = providers[initialProvider]
        val groups = TranslationProviderCategory.entries.mapNotNull { category ->
            providers.filter { it.category == category }.takeIf { it.isNotEmpty() }?.let { category to it }
        }
        var selectedGroup = groups.indexOfFirst { it.first == selectedProvider.category }
        var visibleProviders = groups[selectedGroup].second
        label(R.string.translation_provider_category)
        val categorySpinner = spinner()
        categorySpinner.adapter = adapter(groups.map { activity.getString(categoryLabel(it.first)) })
        categorySpinner.setSelection(selectedGroup)
        label(R.string.translation_provider)
        val providerSpinner = spinner()
        providerSpinner.adapter = adapter(visibleProviders.map { it.brandName })
        providerSpinner.setSelection(visibleProviders.indexOf(selectedProvider))
        label(R.string.translation_region)
        val regionSpinner = spinner()
        fun linkButton(label: Int) = Button(activity, null, android.R.attr.borderlessButtonStyle).apply {
            setText(label)
            isAllCaps = false
        }
        fun linkRow(first: Button, second: Button) = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            addView(first, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(second, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            layout.addView(this)
        }
        val providerWebsite = linkButton(R.string.translation_provider_website)
        val providerDocs = linkButton(R.string.translation_provider_docs)
        val providerKey = linkButton(R.string.translation_provider_api_key_page)
        val providerBilling = linkButton(R.string.translation_provider_billing)
        val informationLinks = linkRow(providerWebsite, providerDocs)
        val accountLinks = linkRow(providerKey, providerBilling)
        val endpoint = field(R.string.translation_endpoint, previous?.baseUrl.orEmpty())
        val localHttp = CheckBox(activity).apply {
            setText(R.string.translation_allow_local_http)
            visibility = if (OpenAiEndpointAddress.isAllowedLocalHttp(endpoint.text.toString())) View.VISIBLE else View.GONE
            isChecked = previous?.allowLocalHttp == true && visibility == View.VISIBLE
        }
        layout.addView(localHttp)
        endpoint.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                localHttp.isChecked = false
                localHttp.visibility = if (OpenAiEndpointAddress.isAllowedLocalHttp(text.toString())) View.VISIBLE else View.GONE
            }
            override fun afterTextChanged(text: Editable?) = Unit
        })
        label(R.string.translation_protocol)
        val protocolSpinner = spinner()
        protocolSpinner.adapter = adapter(listOf(
            activity.getString(R.string.translation_protocol_auto), "OpenAI Chat Completions", "OpenAI Responses", "Anthropic Messages", "Gemini API",
        ))
        protocolSpinner.setSelection(protocols.indexOf(previous?.protocol).takeIf { it >= 0 } ?: 0)
        val model = field(R.string.translation_model, previous?.modelName.orEmpty())
        val key = field(if (previous == null) R.string.translation_api_key else R.string.translation_api_key_optional, secret = true)
        val limits = previous?.limits ?: TranslationLimits()
        val limitFields = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        fun limitField(label: Int, value: Int?, range: IntRange): EditText {
            val fieldId = View.generateViewId()
            limitFields.addView(TextView(activity).apply {
                text = activity.getString(label, range.first, range.last)
                labelFor = fieldId
            })
            return EditText(activity).apply {
                id = fieldId
                setSingleLine(true)
                inputType = InputType.TYPE_CLASS_NUMBER
                setText(value?.toString().orEmpty())
                limitFields.addView(this)
            }
        }
        val timeout = limitField(R.string.translation_timeout_seconds, limits.timeoutSeconds, TranslationLimits.TIMEOUT_SECONDS)
        val concurrency = limitField(R.string.translation_concurrency, limits.concurrency, TranslationLimits.CONCURRENCY)
        val maxTokens = limitField(R.string.translation_output_tokens, limits.maxOutputTokens, TranslationLimits.OUTPUT_TOKENS)
        val showLimits = CheckBox(activity).apply {
            setText(R.string.translation_request_limits)
            setOnCheckedChangeListener { _, checked -> limitFields.visibility = if (checked) View.VISIBLE else View.GONE }
        }
        layout.addView(showLimits)
        layout.addView(limitFields)
        var scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val chooseModel = Button(activity).apply { setText(R.string.translation_models_choose); isEnabled = previous != null }
        val refreshModels = Button(activity).apply { setText(R.string.translation_models_load); isEnabled = previous != null }
        layout.addView(chooseModel)
        layout.addView(refreshModels)
        val modelStatus = TextView(activity)
        layout.addView(modelStatus)
        fun regionsFor(provider: TranslationProviderPreset): List<TranslationServiceRegion> {
            if (previous == null || provider.id != previous.providerId || provider.regions.any { it.id == previous.serviceRegionId }) {
                return provider.regions
            }
            return provider.regions + TranslationServiceRegion(previous.serviceRegionId, previous.serviceRegionId,
                previous.baseUrl, "", "", "", emptySet(), "")
        }
        var regions = regionsFor(selectedProvider)
        var selectedRegion = previous?.serviceRegionId ?: regions.firstOrNull()?.id ?: "custom"
        var previousDefaultProtocol = regions.firstOrNull { it.id == selectedRegion }?.defaultProtocol

        fun updateProviderLinks(region: TranslationServiceRegion?) {
            fun bind(button: Button, address: String?) {
                val url = address?.let(Uri::parse)?.takeIf {
                    it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null
                }
                button.visibility = if (url == null) View.GONE else View.VISIBLE
                button.setOnClickListener {
                    if (url != null && currentOwner() == owner && !activity.isFinishing && !activity.isDestroyed) {
                        AppOpener.openInCustomTabsOrBrowser(activity, url.toString())
                    }
                }
            }
            val website = selectedProvider.officialWebsite
            val documentation = region?.documentationUrl
            val keyPage = region?.apiKeyUrl?.takeIf(String::isNotBlank)
            val console = region?.apiConsoleUrl?.takeIf { it != website && it != documentation }
            bind(providerWebsite, website)
            bind(providerDocs, documentation?.takeUnless { it == website })
            providerKey.setText(if (keyPage == null) R.string.translation_provider_console
                else R.string.translation_provider_api_key_page)
            bind(providerKey, keyPage ?: console)
            // 账号仍使用保存的 API 地址。计费入口仅用于打开目录中的公开页面。
            bind(providerBilling, selectedProvider.billingPage(region))
            informationLinks.visibility = if (providerWebsite.visibility == View.VISIBLE ||
                providerDocs.visibility == View.VISIBLE) View.VISIBLE else View.GONE
            accountLinks.visibility = if (providerKey.visibility == View.VISIBLE ||
                providerBilling.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        }

        fun applyRegionDefaults(region: TranslationServiceRegion?) {
            updateProviderLinks(region)
            endpoint.setText(region?.baseUrl.orEmpty())
            val defaultProtocol = region?.defaultProtocol
            if (defaultProtocol != null) {
                val position = protocols.indexOf(defaultProtocol)
                if (position >= 0) protocolSpinner.setSelection(position)
            } else if (protocols.getOrNull(protocolSpinner.selectedItemPosition) == previousDefaultProtocol) {
                protocolSpinner.setSelection(protocols.indexOf(TranslationProtocol.OPENAI_AUTO))
            }
            previousDefaultProtocol = defaultProtocol
        }

        fun loadRegions(keepCurrent: Boolean) {
            regions = regionsFor(selectedProvider)
            val names = if (regions.isEmpty()) listOf(activity.getString(R.string.translation_custom_region)) else regions.map { it.nativeName }
            regionSpinner.adapter = adapter(names)
            val index = regions.indexOfFirst { it.id == selectedRegion }.takeIf { it >= 0 } ?: 0
            selectedRegion = regions.getOrNull(index)?.id ?: "custom"
            regionSpinner.setSelection(index)
            if (keepCurrent) updateProviderLinks(regions.getOrNull(index))
            else applyRegionDefaults(regions.getOrNull(index))
        }
        loadRegions(previous != null)
        fun selectProvider(provider: TranslationProviderPreset) {
            if (provider.id == selectedProvider.id) return
            selectedProvider = provider
            selectedRegion = provider.regions.firstOrNull()?.id ?: "custom"
            key.text.clear()
            loadRegions(false)
        }
        fun confirmSelectionChange(spinner: Spinner, previousPosition: Int, position: Int): Boolean {
            if (key.text.isEmpty()) return true
            spinner.setSelection(previousPosition)
            ScreenDialog.Builder(activity).setMessage(R.string.translation_discard_entered_key)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    key.text.clear()
                    spinner.setSelection(position)
                }.show()
            return false
        }
        fun selectionIsSettled(): Boolean = categorySpinner.selectedItemPosition == selectedGroup &&
            visibleProviders.getOrNull(providerSpinner.selectedItemPosition)?.id == selectedProvider.id &&
            (regions.getOrNull(regionSpinner.selectedItemPosition)?.id ?: "custom") == selectedRegion

        fun selectionMatches(account: TranslationAccount): Boolean = currentOwner() == owner &&
            selectionIsSettled() && selectedProvider.id == account.providerId &&
            selectedRegion == account.serviceRegionId && endpoint.text.toString().trim() == account.baseUrl &&
            protocols.getOrNull(protocolSpinner.selectedItemPosition) == account.protocol &&
            localHttp.isChecked == account.allowLocalHttp && key.text.isEmpty()

        val accountSnapshot = previous
        var lastCatalog: TranslationModelCatalogResult? = null
        fun updateModelStatus() {
            val models = lastCatalog ?: return
            if (accountSnapshot == null || !selectionMatches(accountSnapshot)) {
                modelStatus.setText(R.string.translation_models_save_first)
                return
            }
            val status = when {
                !models.discoverySupported -> activity.getString(R.string.translation_models_unsupported)
                models.isStale -> activity.getString(R.string.translation_models_stale)
                else -> activity.getString(R.string.translation_models_count, models.models.size)
            }
            val currentModelId = model.text.toString().trim()
            modelStatus.text = if (models.discoverySupported && !models.isStale && currentModelId.isNotEmpty() &&
                models.models.none { !it.isManual && it.id == currentModelId }) {
                "$status\n${activity.getString(R.string.translation_model_unlisted)}"
            } else status
        }
        categorySpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = updateModelStatus()
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateModelStatus()
                if (position == selectedGroup || !confirmSelectionChange(categorySpinner, selectedGroup, position)) return
                selectedGroup = position
                visibleProviders = groups[position].second
                providerSpinner.adapter = adapter(visibleProviders.map { it.brandName })
                providerSpinner.setSelection(0)
                selectProvider(visibleProviders.first())
                updateModelStatus()
            }
        }
        providerSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = updateModelStatus()
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateModelStatus()
                val provider = visibleProviders.getOrNull(position) ?: return
                if (provider.id == selectedProvider.id ||
                    !confirmSelectionChange(providerSpinner, visibleProviders.indexOf(selectedProvider), position)) return
                selectProvider(provider)
                updateModelStatus()
            }
        }
        regionSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = updateModelStatus()
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateModelStatus()
                val region = regions.getOrNull(position) ?: return
                if (region.id == selectedRegion ||
                    !confirmSelectionChange(regionSpinner, regions.indexOfFirst { it.id == selectedRegion }, position)) return
                selectedRegion = region.id
                key.text.clear()
                applyRegionDefaults(region)
                updateModelStatus()
            }
        }

        protocolSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = updateModelStatus()
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = updateModelStatus()
        }
        endpoint.doAfterTextChanged { updateModelStatus() }
        key.doAfterTextChanged { updateModelStatus() }
        localHttp.setOnCheckedChangeListener { _, _ -> updateModelStatus() }
        model.doAfterTextChanged { updateModelStatus() }

        fun loadModels(forceRefresh: Boolean) {
            if (accountSnapshot == null) return
            if (!selectionMatches(accountSnapshot)) {
                Toast.makeText(activity, R.string.translation_models_save_first, Toast.LENGTH_LONG).show()
                return
            }
            chooseModel.isEnabled = false
            refreshModels.isEnabled = false
            lastCatalog = null
            modelStatus.setText(R.string.translation_models_loading)
            val modelBeforeRefresh = model.text.toString()
            val modelCatalog = catalog ?: CachedTranslationModelCatalog(
                AndroidTranslationSecretStore(activity.applicationContext), KoogModelDiscovery(),
            ).also { catalog = it }
            scope.launch {
                val result = runCatching {
                    val models = withContext(Dispatchers.IO) {
                        modelCatalog.getModels(accountSnapshot, forceRefresh = forceRefresh) {
                            withContext(Dispatchers.Main) {
                                require(selectionMatches(accountSnapshot)) { "翻译配置已更改" }
                            }
                            require(currentOwner() == owner && store.list(owner).any { it == accountSnapshot }) {
                                "翻译配置已更改"
                            }
                        }
                    }
                    awaitFavoriteWrites(accountSnapshot.id)
                    models to withContext(Dispatchers.IO) { store.favoriteModels(accountSnapshot) }
                }
                if (result.exceptionOrNull() is CancellationException) return@launch
                if (currentOwner() != owner) return@launch
                chooseModel.isEnabled = true
                refreshModels.isEnabled = true
                if (!selectionMatches(accountSnapshot)) {
                    modelStatus.setText(R.string.translation_models_save_first)
                    return@launch
                }
                val (models, favorites) = result.getOrElse {
                    modelStatus.setText(R.string.translation_models_error)
                    return@launch
                }
                lastCatalog = models
                updateModelStatus()
                if (models.models.isNotEmpty() && model.text.toString() == modelBeforeRefresh) {
                    showModels(activity, models.models, favorites, { id, favorite ->
                        check(selectionMatches(accountSnapshot))
                        awaitFavoriteWrites(accountSnapshot.id)
                        check(selectionMatches(accountSnapshot))
                        val write = CompletableDeferred<Unit>()
                        pendingFavoriteWrites[accountSnapshot.id] = write
                        try {
                            withContext(Dispatchers.IO) { store.setModelFavorite(accountSnapshot, id, favorite) }
                        } finally {
                            pendingFavoriteWrites.remove(accountSnapshot.id)
                            write.complete(Unit)
                        }
                    }) { selected ->
                        if (selectionMatches(accountSnapshot) && model.text.toString() == modelBeforeRefresh) {
                            model.setText(selected.id)
                        }
                    }
                }
            }
        }

        chooseModel.setOnClickListener { loadModels(forceRefresh = false) }
        refreshModels.setOnClickListener { loadModels(forceRefresh = true) }

        val builder = ScreenDialog.Builder(activity)
            .setTitle(if (previous == null) R.string.translation_add_account else R.string.translation_edit_account)
            .setView(ScrollView(activity).apply { addView(layout) })
            .setPositiveButton(R.string.translation_save, null)
            .setNegativeButton(R.string.cancel, null)
        if (previous != null) builder.setNeutralButton(R.string.translation_delete, null)
        val dialog = builder.create()
        dialog.setOnDismissListener {
            key.text.clear()
            scope.cancel()
        }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (currentOwner() != owner) { dialog.dismiss(); return@setOnClickListener }
                if (!selectionIsSettled()) return@setOnClickListener
                fun parseLimit(field: EditText, range: IntRange): Int? {
                    val parsed = field.text.toString().trim().toIntOrNull()
                    if (parsed == null || parsed !in range) {
                        showLimits.isChecked = true
                        field.error = activity.getString(R.string.translation_limit_invalid, range.first, range.last)
                        field.requestFocus()
                        return null
                    }
                    return parsed
                }
                val timeoutValue = parseLimit(timeout, TranslationLimits.TIMEOUT_SECONDS) ?: return@setOnClickListener
                val concurrencyValue = parseLimit(concurrency, TranslationLimits.CONCURRENCY) ?: return@setOnClickListener
                val tokenLimit = if (maxTokens.text.isBlank()) null else {
                    parseLimit(maxTokens, TranslationLimits.OUTPUT_TOKENS) ?: return@setOnClickListener
                }
                val entered = key.text
                val apiKey = if (entered.isEmpty()) null else CharArray(entered.length) { entered[it] }
                if (endpoint.text.isNullOrBlank() || model.text.isNullOrBlank() || (previous == null && apiKey == null)) {
                    apiKey?.fill('\u0000')
                    Toast.makeText(activity, R.string.translation_required_fields, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val account = TranslationAccount(
                    id = previous?.id ?: UUID.randomUUID().toString(), githubAccountId = owner,
                    providerId = selectedProvider.id, serviceRegionId = selectedRegion,
                    baseUrl = endpoint.text.toString().trim(), modelName = model.text.toString().trim(),
                    protocol = protocols[protocolSpinner.selectedItemPosition], secretRef = previous?.secretRef.orEmpty(),
                    configVersion = previous?.configVersion ?: 0, allowLocalHttp = localHttp.isChecked,
                    limits = TranslationLimits(timeoutValue, concurrencyValue, tokenLimit),
                )
                if (previous != null && apiKey == null && (previous.providerId != account.providerId ||
                    previous.serviceRegionId != account.serviceRegionId || previous.baseUrl != account.baseUrl)) {
                    Toast.makeText(activity, R.string.translation_reenter_key, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                scope.cancel()
                key.text.clear()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                if (previous != null) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isEnabled = false
                dialog.setCancelable(false)
                executor.execute {
                    val result = try { runCatching { store.save(account, apiKey) } } finally { apiKey?.fill('\u0000') }
                    activity.runOnUiThread {
                        if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        if (result.isSuccess) {
                            dialog.dismiss()
                            if (currentOwner() == owner) show(activity)
                        } else {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = true
                            if (previous != null) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isEnabled = true
                            dialog.setCancelable(true)
                            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
                            Toast.makeText(activity, R.string.translation_save_error, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            if (previous != null) dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                ScreenDialog.Builder(activity).setMessage(R.string.translation_delete_confirm)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.translation_delete) { _, _ ->
                        if (currentOwner() != owner) { dialog.dismiss(); return@setPositiveButton }
                        scope.cancel()
                        dialog.dismiss()
                        executor.execute {
                            val result = runCatching { store.delete(owner, previous.id, previous.configVersion) }
                            activity.runOnUiThread {
                                if (activity.isFinishing || activity.isDestroyed || currentOwner() != owner) return@runOnUiThread
                                if (result.isSuccess) show(activity)
                                else Toast.makeText(activity, R.string.translation_storage_error, Toast.LENGTH_LONG).show()
                            }
                        }
                    }.show()
            }
        }
        dialog.show()
    }

    private fun currentOwner(): String? = TranslationSession.currentOwner()

    internal fun showModels(
        activity: Activity,
        choices: List<TranslationModelOption>,
        existingFavorites: Set<String>,
        setFavorite: suspend (String, Boolean) -> Set<String>,
        onSelect: (TranslationModelOption) -> Unit,
    ) {
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (16 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
        }
        val search = EditText(activity).apply {
            setSingleLine(true)
            setHint(R.string.translation_models_search)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val list = ListView(activity)
        val textOnly = CheckBox(activity).apply { setText(R.string.translation_models_text_only) }
        val favoritesOnly = CheckBox(activity).apply { setText(R.string.translation_models_favorites_only) }
        val empty = TextView(activity).apply {
            setText(R.string.translation_models_no_match)
            gravity = android.view.Gravity.CENTER
            visibility = View.GONE
        }
        val results = FrameLayout(activity).apply {
            addView(list, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(empty, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        }
        list.emptyView = empty
        content.addView(search)
        content.addView(textOnly)
        content.addView(favoritesOnly)
        content.addView(results, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            (320 * activity.resources.displayMetrics.density).toInt()))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        var favorites = existingFavorites
        var saving = false
        val order = compareByDescending<TranslationModelOption> { it.id in favorites }
            .thenBy { it.supportsTextTranslation != true }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.id }
        var sortedChoices = choices.sortedWith(order)
        val dialog = ScreenDialog.Builder(activity).setTitle(R.string.translation_models_choose)
            .setView(content).setNegativeButton(R.string.cancel, null).create()
        val adapter = object : ArrayAdapter<TranslationModelOption>(activity, R.layout.layout_item_translation_model) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = convertView ?: LayoutInflater.from(activity)
                    .inflate(R.layout.layout_item_translation_model, parent, false)
                val item = requireNotNull(getItem(position))
                val label = item.displayName?.let { "$it · ${item.id}" } ?: item.id
                row.findViewById<TextView>(R.id.translation_model_label).text = label
                row.findViewById<TextView>(R.id.translation_model_text_status).apply {
                    visibility = if (item.supportsTextTranslation == true) View.GONE else View.VISIBLE
                    setText(if (item.supportsTextTranslation == false) R.string.translation_model_text_unsupported
                        else R.string.translation_model_text_unknown)
                }
                row.setOnClickListener {
                    onSelect(item)
                    dialog.dismiss()
                }
                row.findViewById<ImageButton>(R.id.translation_model_favorite).apply {
                    val starred = item.id in favorites
                    setImageResource(if (starred) R.drawable.ic_star_title else R.drawable.ic_un_star_title)
                    contentDescription = activity.getString(
                        if (starred) R.string.translation_model_unfavorite else R.string.translation_model_favorite, label,
                    )
                    setOnClickListener {
                        if (!saving) {
                            saving = true
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                try {
                                    favorites = setFavorite(item.id, item.id !in favorites)
                                    if (dialog.isShowing) {
                                        sortedChoices = choices.sortedWith(order)
                                        updateModels()
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    if (!activity.isFinishing && !activity.isDestroyed) {
                                        Toast.makeText(activity, R.string.translation_save_error, Toast.LENGTH_LONG).show()
                                    }
                                } finally {
                                    saving = false
                                    if (!dialog.isShowing) scope.cancel()
                                }
                            }
                        }
                    }
                }
                return row
            }

            fun updateModels() {
                val needle = search.text.toString().trim()
                val matching = sortedChoices.filter { item ->
                    (!favoritesOnly.isChecked || item.id in favorites) &&
                        (!textOnly.isChecked || item.supportsTextTranslation == true) &&
                        (item.id.contains(needle, ignoreCase = true) || item.displayName?.contains(needle, ignoreCase = true) == true)
                }
                setNotifyOnChange(false)
                clear()
                addAll(matching)
                notifyDataSetChanged()
            }
        }
        list.adapter = adapter
        adapter.updateModels()
        list.setOnItemClickListener { _, _, position, _ ->
            adapter.getItem(position)?.let(onSelect)
            dialog.dismiss()
        }
        dialog.setOnDismissListener {
            // 已受理的收藏写入可以在关闭模型选择器后完成。
            if (!saving) scope.cancel()
        }
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = adapter.updateModels()
            override fun afterTextChanged(s: Editable?) = Unit
        })
        textOnly.setOnCheckedChangeListener { _, _ -> adapter.updateModels() }
        favoritesOnly.setOnCheckedChangeListener { _, _ -> adapter.updateModels() }
        dialog.show()
    }

    private fun categoryLabel(category: TranslationProviderCategory): Int = when (category) {
        TranslationProviderCategory.OFFICIAL_PLATFORM -> R.string.translation_category_official
        TranslationProviderCategory.CLOUD_PLATFORM -> R.string.translation_category_cloud
        TranslationProviderCategory.AGGREGATOR -> R.string.translation_category_aggregator
        TranslationProviderCategory.THIRD_PARTY_RELAY -> R.string.translation_category_relay
        TranslationProviderCategory.SELF_HOSTED -> R.string.translation_category_self_hosted
        TranslationProviderCategory.CUSTOM -> R.string.translation_category_custom
    }
}
