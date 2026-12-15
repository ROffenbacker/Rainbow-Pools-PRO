package com.example.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.example.data.model.CompanyBranding
import com.example.data.model.CompanyChemicalParameters
import com.example.data.model.EmailConfig
import com.example.data.model.Invoice
import com.example.data.model.ServiceReport

/**
 * Launches Android's native Print / Save as PDF dialog using a hardened, JS-disabled WebView
 * so invoices and service reports preserve full company branding (logo, brand colors,
 * contact details, and exact print layout) without requiring storage permissions.
 */
object BrandedPrintHelper {
    // Holds the WebView alive until the system print adapter takes over
    @Volatile
    private var activePrintWebView: WebView? = null

    fun printBrandedHtml(
        context: Context,
        jobName: String,
        htmlDocument: String
    ) {
        val runPrint = {
            try {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                if (printManager == null) {
                    Toast.makeText(context, "Print / Save PDF is unavailable on this device.", Toast.LENGTH_SHORT).show()
                } else {
                    val safeJobName = jobName
                        .replace(Regex("[^A-Za-z0-9 _\\-.]"), " ")
                        .trim()
                        .ifBlank { "Branded Pool Document" }

                    val webView = WebView(context).apply {
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.loadsImagesAutomatically = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                    }

                    webView.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                        override fun onPageFinished(view: WebView, url: String?) {
                            try {
                                val adapter = view.createPrintDocumentAdapter(safeJobName)
                                val attrs = PrintAttributes.Builder()
                                    .setMediaSize(PrintAttributes.MediaSize.NA_LETTER)
                                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                                    .build()
                                printManager.print(safeJobName, adapter, attrs)
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "Could not start Print / Save PDF: ${e.localizedMessage ?: "error"}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } finally {
                                activePrintWebView = null
                            }
                        }
                    }

                    activePrintWebView = webView
                    webView.loadDataWithBaseURL(null, htmlDocument, "text/html", "UTF-8", null)
                }
            } catch (e: Exception) {
                activePrintWebView = null
                Toast.makeText(
                    context,
                    "Print / Save PDF failed: ${e.localizedMessage ?: "error"}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            runPrint()
        } else {
            Handler(Looper.getMainLooper()).post(runPrint)
        }
    }

    fun printInvoice(
        context: Context,
        invoice: Invoice,
        companyName: String,
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485",
        branding: CompanyBranding = CompanyBranding(),
        fundingConfig: DirectFundingConfig? = null
    ) {
        val resolvedName = branding.companyName.ifBlank { companyName }.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
        val html = ReportShareHelper.formatHtmlInvoice(
            invoice = invoice,
            companyName = resolvedName,
            senderEmail = senderEmail,
            companyPhone = companyPhone,
            branding = branding,
            fundingConfig = fundingConfig,
            context = context
        )
        printBrandedHtml(
            context = context,
            jobName = "$resolvedName - Invoice ${invoice.invoiceNumber} - ${invoice.customerName}",
            htmlDocument = html
        )
    }

    fun printServiceReport(
        context: Context,
        report: ServiceReport,
        companyName: String,
        parameters: CompanyChemicalParameters = CompanyChemicalParameters(),
        senderEmail: String = EmailConfig.DEFAULT_SENDER_EMAIL,
        companyPhone: String = "(813) 701-4485",
        branding: CompanyBranding = CompanyBranding()
    ) {
        val resolvedName = branding.companyName.ifBlank { companyName }.ifBlank { EmailConfig.DEFAULT_SENDER_NAME }
        val html = ReportShareHelper.formatHtmlReport(
            report = report,
            context = context,
            companyName = resolvedName,
            parameters = parameters,
            senderEmail = senderEmail,
            companyPhone = companyPhone,
            branding = branding
        )
        printBrandedHtml(
            context = context,
            jobName = "$resolvedName - Service Report - ${report.customerName}",
            htmlDocument = html
        )
    }
}
