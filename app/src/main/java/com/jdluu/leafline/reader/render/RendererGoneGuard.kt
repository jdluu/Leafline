package com.jdluu.leafline.reader.render

import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Bundle
import android.os.Message
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ClientCertRequest
import android.webkit.HttpAuthHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager

/**
 * Keeps Leafline open when the process that draws a book's pages crashes or is killed.
 *
 * A WebView whose client does not handle [WebViewClient.onRenderProcessGone] takes the whole
 * app down with its renderer, and Readium's page clients do not handle it. Each page's client
 * is wrapped as its view is created: the wrapper passes every call through to Readium and
 * reports a lost renderer to [onRendererGone] instead of letting the app die.
 */
class RendererGoneGuard(
    private val onRendererGone: (crashed: Boolean) -> Unit,
) : FragmentManager.FragmentLifecycleCallbacks() {

    override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
        guardWebViewsIn(v)
    }

    private fun guardWebViewsIn(view: View) {
        if (view is WebView) {
            val client = view.webViewClient
            if (client !is GuardedClient) view.webViewClient = GuardedClient(client, onRendererGone)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) guardWebViewsIn(view.getChildAt(i))
        }
    }

    private class GuardedClient(
        private val inner: WebViewClient,
        private val onRendererGone: (crashed: Boolean) -> Unit,
    ) : WebViewClient() {

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            // The WebView is unusable now; the reader replaces it rather than touching it again.
            onRendererGone(detail.didCrash())
            return true
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            inner.shouldOverrideUrlLoading(view, request)

        @Deprecated("Deprecated in Java")
        override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean =
            @Suppress("DEPRECATION") inner.shouldOverrideUrlLoading(view, url)

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            inner.shouldInterceptRequest(view, request)

        @Deprecated("Deprecated in Java")
        override fun shouldInterceptRequest(view: WebView, url: String): WebResourceResponse? =
            @Suppress("DEPRECATION") inner.shouldInterceptRequest(view, url)

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) =
            inner.onPageStarted(view, url, favicon)

        override fun onPageFinished(view: WebView, url: String?) = inner.onPageFinished(view, url)

        override fun onPageCommitVisible(view: WebView, url: String?) = inner.onPageCommitVisible(view, url)

        override fun onLoadResource(view: WebView, url: String?) = inner.onLoadResource(view, url)

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) =
            inner.onReceivedError(view, request, error)

        @Deprecated("Deprecated in Java")
        override fun onReceivedError(view: WebView, errorCode: Int, description: String?, failingUrl: String?) =
            @Suppress("DEPRECATION") inner.onReceivedError(view, errorCode, description, failingUrl)

        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) =
            inner.onReceivedHttpError(view, request, errorResponse)

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) =
            inner.onReceivedSslError(view, handler, error)

        override fun onReceivedClientCertRequest(view: WebView, request: ClientCertRequest) =
            inner.onReceivedClientCertRequest(view, request)

        override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String?, realm: String?) =
            inner.onReceivedHttpAuthRequest(view, handler, host, realm)

        override fun onFormResubmission(view: WebView, dontResend: Message, resend: Message) =
            inner.onFormResubmission(view, dontResend, resend)

        override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) =
            inner.doUpdateVisitedHistory(view, url, isReload)

        override fun shouldOverrideKeyEvent(view: WebView, event: KeyEvent): Boolean =
            inner.shouldOverrideKeyEvent(view, event)

        override fun onUnhandledKeyEvent(view: WebView, event: KeyEvent) = inner.onUnhandledKeyEvent(view, event)

        override fun onScaleChanged(view: WebView, oldScale: Float, newScale: Float) =
            inner.onScaleChanged(view, oldScale, newScale)
    }
}
