package com.vfl.visitautofill

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject

data class Customer(
    val id: Int,
    val center: String,
    val loanId: String,
    val name: String,
    val phone: String
)

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var etSearch: EditText
    private lateinit var spCenter: Spinner
    private lateinit var spCustomer: Spinner
    private lateinit var btnPrev: Button
    private lateinit var btnNext: Button
    private lateinit var btnAutoFill: Button
    private lateinit var btnMarkDone: Button
    private lateinit var btnReloadForm: Button
    private lateinit var tvStatus: TextView

    private val allCustomers = mutableListOf<Customer>()
    private var filteredCustomers = listOf<Customer>()
    private val doneIds = mutableSetOf<Int>()

    private val formUrl = "https://forms.cloud.microsoft/pages/responsepage.aspx?id=A2gMs8FWBk2LUYcalxfLGMAFquYIo1BOt44EQXOv_FVUQ1BGSTc1SDVTOUJEVUZFN1A4MU1aSVVCVi4u&route=shorturl"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        etSearch = findViewById(R.id.etSearch)
        spCenter = findViewById(R.id.spCenter)
        spCustomer = findViewById(R.id.spCustomer)
        btnPrev = findViewById(R.id.btnPrev)
        btnNext = findViewById(R.id.btnNext)
        btnAutoFill = findViewById(R.id.btnAutoFill)
        btnMarkDone = findViewById(R.id.btnMarkDone)
        btnReloadForm = findViewById(R.id.btnReloadForm)
        tvStatus = findViewById(R.id.tvStatus)

        loadDoneState()
        loadCustomersFromAssets()
        setupFilters()
        setupWebView()
        setupListeners()
    }

    private fun loadDoneState() {
        val prefs = getSharedPreferences("visit_prefs", Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("done_ids", emptySet()) ?: emptySet()
        doneIds.clear()
        saved.mapNotNullTo(doneIds) { it.toIntOrNull() }
    }

    private fun saveDoneState() {
        val prefs = getSharedPreferences("visit_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("done_ids", doneIds.map { it.toString() }.toSet()).apply()
    }

    private fun loadCustomersFromAssets() {
        val jsonStr = assets.open("customers.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(jsonStr)
        allCustomers.clear()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            allCustomers.add(
                Customer(
                    id = obj.getInt("id"),
                    center = obj.getString("center"),
                    loanId = obj.getString("loanId"),
                    name = obj.getString("name"),
                    phone = obj.getString("phone")
                )
            )
        }
    }

    private fun setupFilters() {
        val centers = mutableListOf("All Centers")
        centers.addAll(allCustomers.map { it.center }.distinct().sorted())
        val centerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, centers)
        centerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spCenter.adapter = centerAdapter
        applyFilter()
    }

    private fun applyFilter(keepCustomerId: Int? = null) {
        val q = etSearch.text.toString().trim().lowercase()
        val selectedCenter = spCenter.selectedItem?.toString() ?: "All Centers"

        filteredCustomers = allCustomers.filter { c ->
            val matchCenter = (selectedCenter == "All Centers" || c.center == selectedCenter)
            val matchQuery = q.isEmpty() ||
                c.name.lowercase().contains(q) ||
                c.loanId.lowercase().contains(q) ||
                c.phone.contains(q) ||
                c.center.lowercase().contains(q)
            matchCenter && matchQuery
        }

        val labels = if (filteredCustomers.isEmpty()) {
            listOf("No matching customers")
        } else {
            filteredCustomers.map { c ->
                val prefix = if (doneIds.contains(c.id)) "✓ " else ""
                "$prefix#${c.id} ${c.name} (${c.center})"
            }
        }

        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, labels)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spCustomer.adapter = adapter

        if (keepCustomerId != null) {
            val idx = filteredCustomers.indexOfFirst { it.id == keepCustomerId }
            if (idx >= 0) spCustomer.setSelection(idx)
        }
        updateStatusBar()
    }

    private fun currentCustomer(): Customer? {
        val idx = spCustomer.selectedItemPosition
        return if (idx in filteredCustomers.indices) filteredCustomers[idx] else null
    }

    private fun updateStatusBar() {
        val c = currentCustomer()
        if (c == null) {
            tvStatus.text = "0 matches • Done: ${doneIds.size}/${allCustomers.size}"
        } else {
            val doneTag = if (doneIds.contains(c.id)) " [DONE]" else ""
            tvStatus.text = "Loan: ${c.loanId} | Ph: ${c.phone} | Done: ${doneIds.size}/${allCustomers.size}$doneTag"
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        }

        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                tvStatus.text = "Form loaded • Tap AUTO-FILL FORM"
            }
        }
        webView.loadUrl(formUrl)
    }

    private fun setupListeners() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        spCenter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                applyFilter()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spCustomer.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                updateStatusBar()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnPrev.setOnClickListener {
            val pos = spCustomer.selectedItemPosition
            if (pos > 0) spCustomer.setSelection(pos - 1)
        }

        btnNext.setOnClickListener {
            val pos = spCustomer.selectedItemPosition
            if (pos < filteredCustomers.size - 1) spCustomer.setSelection(pos + 1)
        }

        btnReloadForm.setOnClickListener {
            webView.loadUrl(formUrl)
            tvStatus.text = "Loading fresh form..."
        }

        btnMarkDone.setOnClickListener {
            val c = currentCustomer() ?: return@setOnClickListener
            if (doneIds.contains(c.id)) {
                doneIds.remove(c.id)
                Toast.makeText(this, "Unmarked #${c.id}", Toast.LENGTH_SHORT).show()
            } else {
                doneIds.add(c.id)
                Toast.makeText(this, "Marked #${c.id} ${c.name} Done!", Toast.LENGTH_SHORT).show()
            }
            saveDoneState()
            val nextIdx = (spCustomer.selectedItemPosition + 1).coerceAtMost(filteredCustomers.size - 1)
            val nextId = filteredCustomers.getOrNull(nextIdx)?.id
            applyFilter(keepCustomerId = nextId)
        }

        btnAutoFill.setOnClickListener {
            val c = currentCustomer()
            if (c == null) {
                Toast.makeText(this, "Select a customer first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            injectAutoFillScript(c)
        }
    }

    private fun injectAutoFillScript(c: Customer) {
        val payload = JSONObject().apply {
            put("empId", "VF02163")
            put("empName", "Ajimol P")
            put("designation", "Other")
            put("companion", "Other")
            put("location", "138-Cherthala")
            put("customerType", "Hard Bucket")
            put("customerBelongsTo", "VFL")
            put("customerName", c.name)
            put("contactNumber", c.phone)
            put("loanId", c.loanId)
            put("centerName", c.center)
        }.toString()

        val js = """
            (async function() {
                const data = $payload;
                const sleep = (ms) => new Promise(r => setTimeout(r, ms));

                function setNativeValue(el, value) {
                    if (!el) return false;
                    el.focus();
                    const proto = el.tagName === 'TEXTAREA'
                        ? window.HTMLTextAreaElement.prototype
                        : window.HTMLInputElement.prototype;
                    const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
                    if (setter) {
                        setter.call(el, value);
                    } else {
                        el.value = value;
                    }
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                    el.blur();
                    return true;
                }

                function findQuestionContainer(labelText) {
                    const target = labelText.trim().toLowerCase();
                    const items = document.querySelectorAll('[data-automation-id="questionItem"], div[role="listitem"], .office-form-question');
                    for (const item of items) {
                        const titleEl = item.querySelector('[data-automation-id="questionTitle"], .office-form-question-title, [id*="QuestionId"]');
                        const txt = (titleEl ? titleEl.innerText : item.innerText || '').trim().toLowerCase();
                        if (txt.includes(target)) return item;
                    }
                    return null;
                }

                function fillTextQuestion(label, val) {
                    const box = findQuestionContainer(label);
                    if (!box) return false;
                    const inp = box.querySelector('input[type="text"], input[type="number"], input:not([type="radio"]):not([type="checkbox"]), textarea');
                    return setNativeValue(inp, val);
                }

                function clickChoiceOption(label, optionText) {
                    const box = findQuestionContainer(label);
                    if (!box) return false;
                    const target = optionText.trim().toLowerCase();
                    const candidates = box.querySelectorAll('input[type="radio"], input[type="checkbox"], [role="radio"], [role="checkbox"], label, span');
                    for (const el of candidates) {
                        const t = (el.getAttribute('aria-label') || el.value || el.innerText || '').trim().toLowerCase();
                        if (t === target || t.includes(target)) {
                            el.click();
                            return true;
                        }
                    }
                    return false;
                }

                async function selectDropdownOption(label, optionText) {
                    const box = findQuestionContainer(label);
                    if (!box) return false;
                    const trigger = box.querySelector('[role="button"], [aria-haspopup="listbox"], select, .select-placeholder');
                    if (!trigger) return false;
                    if (trigger.tagName === 'SELECT') {
                        for (const opt of trigger.options) {
                            if (opt.text.toLowerCase().includes(optionText.toLowerCase())) {
                                trigger.value = opt.value;
                                trigger.dispatchEvent(new Event('change', { bubbles: true }));
                                return true;
                            }
                        }
                    }
                    trigger.click();
                    await sleep(250);
                    const target = optionText.trim().toLowerCase();
                    const options = document.querySelectorAll('[role="option"], [role="listbox"] div, .select-option');
                    for (const opt of options) {
                        const t = (opt.innerText || opt.getAttribute('aria-label') || '').trim().toLowerCase();
                        if (t === target || t.includes(target)) {
                            opt.click();
                            await sleep(150);
                            return true;
                        }
                    }
                    return false;
                }

                let filled = 0;
                if (fillTextQuestion('Emp Id', data.empId)) filled++;
                if (fillTextQuestion('Emp Name', data.empName)) filled++;
                if (await selectDropdownOption('Designation', data.designation)) filled++;
                if (clickChoiceOption('Companion', data.companion)) filled++;
                if (await selectDropdownOption('Location', data.location)) filled++;
                if (clickChoiceOption('Customer Type', data.customerType)) filled++;
                if (clickChoiceOption('Customer Belongs to', data.customerBelongsTo)) filled++;
                await sleep(200);
                if (fillTextQuestion('Customer Name', data.customerName)) filled++;
                if (fillTextQuestion('Contact Number', data.contactNumber)) filled++;
                if (fillTextQuestion('Loan ID', data.loanId)) filled++;
                if (fillTextQuestion('Center/Area Name', data.centerName)) filled++;

                return 'Filled ' + filled + '/11 fields for ' + data.customerName;
            })();
        """.trimIndent()

        tvStatus.text = "Auto-filling ${c.name}..."
        webView.evaluateJavascript(js) { result ->
            val clean = result?.trim('"') ?: "Done"
            tvStatus.text = "$clean • Select Status of Visit below"
            Toast.makeText(this, "Filled ${c.name}", Toast.LENGTH_SHORT).show()
        }
    }
}
