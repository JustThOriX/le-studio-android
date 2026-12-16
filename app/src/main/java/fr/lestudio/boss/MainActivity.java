package fr.lestudio.boss;

import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Coque « Jarvis » autour du poste de pilotage Le Studio, chargé en ligne dans une WebView.
 * Le contenu du site n'est jamais recopié dans l'APK : chaque mise à jour du site est
 * immédiatement visible dans l'application installée.
 */
public class MainActivity extends Activity {

    private static final String TAG = "LeStudio";
    private static final String SITE_URL = "https://le-studio-lgk2jf.freebuff.site/";
    private static final String SITE_HOST = "le-studio-lgk2jf.freebuff.site";

    private static final long RETRY_DELAY_MS = 12000L;
    private static final long PROBE_INTERVAL_MS = 20000L;
    private static final int PROBE_TIMEOUT_MS = 7000;

    private static final int REQUEST_FILE_CHOOSER = 4201;

    private static final int COLOR_ONLINE = Color.parseColor("#38BDF8");
    private static final int COLOR_OFFLINE = Color.parseColor("#FF5C7A");
    private static final int COLOR_CONNECTING = Color.parseColor("#7DD3FC");

    private enum SiteState { CONNECTING, ONLINE, OFFLINE }

    private LinearLayout header;
    private ReactorView overlayReactor;
    private TextView statusLabel;
    private View statusDot;
    private ImageButton refreshButton;
    private WebView webView;
    private View overlay;
    private TextView overlayTitle;
    private TextView overlayText;
    private Button retryButton;
    private ProgressBar loader;

    private Handler mainHandler;
    private ExecutorService probeExecutor;
    private ObjectAnimator refreshAnimator;
    private ValueCallback<Uri[]> filePathCallback;

    private SiteState state = SiteState.CONNECTING;
    private boolean resumed;
    private boolean destroyed;
    private boolean probeBusy;
    private boolean mainFrameFailed;
    private int probeFailures;

    private final Runnable probeRunnable = new Runnable() {
        @Override
        public void run() {
            probe();
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);

        setContentView(R.layout.activity_main);

        mainHandler = new Handler(Looper.getMainLooper());
        probeExecutor = Executors.newSingleThreadExecutor();

        bindViews();
        applyInsets();
        setupWebView();
        setupActions();

        beginLoad();
    }

    private void bindViews() {
        header = findViewById(R.id.header);
        overlayReactor = findViewById(R.id.overlay_reactor);
        statusLabel = findViewById(R.id.status_label);
        statusDot = findViewById(R.id.status_dot);
        refreshButton = findViewById(R.id.refresh_button);
        webView = findViewById(R.id.webview);
        overlay = findViewById(R.id.overlay);
        overlayTitle = findViewById(R.id.overlay_title);
        overlayText = findViewById(R.id.overlay_text);
        retryButton = findViewById(R.id.retry_button);
        loader = findViewById(R.id.loader);
    }

    private void applyInsets() {
        final View root = findViewById(R.id.root);
        final int baseStart = header.getPaddingStart();
        final int baseTop = header.getPaddingTop();
        final int baseEnd = header.getPaddingEnd();
        final int baseBottom = header.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());

            // Le bandeau passe derrière la barre d'état ; le clavier réduit la zone de contenu.
            view.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            header.setPaddingRelative(baseStart, baseTop + bars.top, baseEnd, baseBottom);
            return windowInsets;
        });

        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(getWindow(), root);
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);
        ViewCompat.requestApplyInsets(root);
    }

    private void setupWebView() {
        webView.setBackgroundColor(Color.parseColor("#04070D"));

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setAllowFileAccess(false);
        // Les champs d'envoi d'images du site ouvrent la galerie / les fichiers via des URI content://.
        settings.setAllowContentAccess(true);
        settings.setGeolocationEnabled(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setSaveFormData(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        webView.setWebViewClient(new StudioWebViewClient());
        webView.setWebChromeClient(new StudioChromeClient());
    }

    private void setupActions() {
        refreshButton.setOnClickListener(view -> {
            if (state == SiteState.OFFLINE) {
                beginLoad();
                return;
            }
            startRefreshSpin();
            if (state == SiteState.ONLINE) {
                mainFrameFailed = false;
                webView.reload();
                scheduleProbe(PROBE_INTERVAL_MS);
            } else {
                beginLoad();
            }
        });

        retryButton.setOnClickListener(view -> {
            if (state != SiteState.CONNECTING) {
                beginLoad();
            }
        });
    }

    private void beginLoad() {
        if (destroyed || webView == null) return;
        state = SiteState.CONNECTING;
        probeFailures = 0;
        mainFrameFailed = false;
        showConnecting();
        webView.loadUrl(SITE_URL);
        scheduleProbe(RETRY_DELAY_MS);
    }

    private void showConnecting() {
        overlay.setVisibility(View.VISIBLE);
        overlayTitle.setText(R.string.overlay_connecting_title);
        overlayText.setText(R.string.overlay_connecting_text);
        retryButton.setVisibility(View.GONE);
        loader.setVisibility(View.VISIBLE);
        overlayReactor.setDimmed(false);
        setStatus(getString(R.string.status_connecting), COLOR_CONNECTING);
    }

    private void showOffline() {
        overlay.setVisibility(View.VISIBLE);
        overlayTitle.setText(R.string.overlay_offline_title);
        overlayText.setText(R.string.overlay_offline_text);
        retryButton.setVisibility(View.VISIBLE);
        loader.setVisibility(View.GONE);
        overlayReactor.setDimmed(true);
        setStatus(getString(R.string.status_offline), COLOR_OFFLINE);
    }

    private void showOnline() {
        overlay.setVisibility(View.GONE);
        setStatus(getString(R.string.status_online), COLOR_ONLINE);
    }

    private void setStatus(String label, int color) {
        statusLabel.setText(label);
        statusDot.setBackgroundTintList(ColorStateList.valueOf(color));
    }

    private void markOnline() {
        if (destroyed) return;
        if (state != SiteState.ONLINE) {
            Log.i(TAG, "Poste de pilotage en ligne : " + SITE_URL);
        }
        state = SiteState.ONLINE;
        probeFailures = 0;
        mainFrameFailed = false;
        showOnline();
        stopRefreshSpin();
        scheduleProbe(PROBE_INTERVAL_MS);
    }

    private void markOffline() {
        if (destroyed) return;
        if (state != SiteState.OFFLINE) {
            Log.i(TAG, "Site injoignable : écran hors ligne affiché.");
        }
        state = SiteState.OFFLINE;
        showOffline();
        stopRefreshSpin();
        scheduleProbe(RETRY_DELAY_MS);
    }

    private void scheduleProbe(long delayMs) {
        if (mainHandler == null) return;
        mainHandler.removeCallbacks(probeRunnable);
        if (resumed && !destroyed) {
            mainHandler.postDelayed(probeRunnable, delayMs);
        }
    }

    private void probe() {
        if (destroyed || probeBusy) return;
        probeBusy = true;
        try {
            probeExecutor.execute(() -> {
                boolean reachable = pingSite();
                if (destroyed || mainHandler == null) return;
                mainHandler.post(() -> onProbeResult(reachable));
            });
        } catch (RejectedExecutionException ignored) {
            probeBusy = false;
        }
    }

    private void onProbeResult(boolean reachable) {
        probeBusy = false;
        if (destroyed) return;

        if (reachable) {
            probeFailures = 0;
            if (state == SiteState.OFFLINE) {
                beginLoad();
                return;
            }
            scheduleProbe(PROBE_INTERVAL_MS);
            return;
        }

        probeFailures++;
        if (state == SiteState.OFFLINE) {
            scheduleProbe(RETRY_DELAY_MS);
            return;
        }
        if (probeFailures >= 2) {
            markOffline();
            return;
        }
        scheduleProbe(RETRY_DELAY_MS);
    }

    private boolean pingSite() {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(SITE_URL);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(PROBE_TIMEOUT_MS);
            connection.setReadTimeout(PROBE_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Cache-Control", "no-cache");
            connection.setRequestMethod("GET");

            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            if (stream != null) {
                try {
                    stream.read(new byte[256]);
                } finally {
                    stream.close();
                }
            }
            return code >= 200 && code < 400;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private boolean isSiteUri(Uri uri) {
        return uri != null
                && "https".equalsIgnoreCase(uri.getScheme())
                && SITE_HOST.equalsIgnoreCase(uri.getHost());
    }

    private boolean isSiteUrl(String url) {
        return url != null && isSiteUri(Uri.parse(url));
    }

    private void openExternal(Uri uri) {
        if (uri == null) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException ignored) {
            // Aucun navigateur disponible : on reste simplement sur la page.
        }
    }

    private void startRefreshSpin() {
        if (refreshButton == null) return;
        if (refreshAnimator != null && refreshAnimator.isRunning()) return;
        refreshButton.setRotation(0f);
        refreshAnimator = ObjectAnimator.ofFloat(refreshButton, View.ROTATION, 0f, 360f);
        refreshAnimator.setDuration(700L);
        refreshAnimator.setInterpolator(new LinearInterpolator());
        refreshAnimator.start();
    }

    private void stopRefreshSpin() {
        if (refreshAnimator != null) {
            refreshAnimator.cancel();
            refreshAnimator = null;
        }
        if (refreshButton != null) {
            refreshButton.setRotation(0f);
        }
    }

    private final class StudioChromeClient extends WebChromeClient {

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (destroyed || callback == null) return false;
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(null);
                filePathCallback = null;
            }
            filePathCallback = callback;

            // Ouvre le sélecteur système (galerie ou fichiers) pour les images du Studio.
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (params != null && params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            }
            try {
                startActivityForResult(Intent.createChooser(intent, "Choisir une image"), REQUEST_FILE_CHOOSER);
                return true;
            } catch (ActivityNotFoundException exception) {
                filePathCallback = null;
                callback.onReceiveValue(null);
                Log.w(TAG, "Aucun sélecteur d'images disponible sur l'appareil.");
                return false;
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_FILE_CHOOSER) {
            super.onActivityResult(requestCode, resultCode, data);
            return;
        }
        ValueCallback<Uri[]> callback = filePathCallback;
        filePathCallback = null;
        if (callback == null) return;

        Uri[] results = null;
        if (resultCode == RESULT_OK && data != null) {
            ClipData clipData = data.getClipData();
            if (clipData != null && clipData.getItemCount() > 0) {
                int count = Math.min(clipData.getItemCount(), 6);
                results = new Uri[count];
                for (int i = 0; i < count; i += 1) {
                    results[i] = clipData.getItemAt(i).getUri();
                }
            } else if (data.getData() != null) {
                results = new Uri[] { data.getData() };
            }
        }
        callback.onReceiveValue(results);
    }

    private final class StudioWebViewClient extends WebViewClient {

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (destroyed) return true;
            Uri uri = request.getUrl();
            if (isSiteUri(uri)) return false;
            openExternal(uri);
            return true;
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            if (destroyed) return;
            if (isSiteUrl(url)) {
                mainFrameFailed = false;
                startRefreshSpin();
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (destroyed) return;
            if (!isSiteUrl(url)) return;
            if (mainFrameFailed) {
                stopRefreshSpin();
                return;
            }
            markOnline();
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (destroyed) return;
            if (request != null && request.isForMainFrame()) {
                mainFrameFailed = true;
                markOffline();
            }
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
            if (destroyed) return;
            if (request != null && request.isForMainFrame()
                    && errorResponse != null && errorResponse.getStatusCode() >= 500) {
                mainFrameFailed = true;
                markOffline();
            }
        }

        @Override
        public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
            handler.cancel();
            if (!destroyed) {
                mainFrameFailed = true;
                markOffline();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (webView != null) {
            webView.onResume();
        }
        scheduleProbe(state == SiteState.OFFLINE ? RETRY_DELAY_MS : PROBE_INTERVAL_MS);
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (mainHandler != null) {
            mainHandler.removeCallbacks(probeRunnable);
        }
        if (webView != null) {
            webView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
        if (probeExecutor != null) {
            probeExecutor.shutdownNow();
        }
        stopRefreshSpin();
        if (filePathCallback != null) {
            filePathCallback.onReceiveValue(null);
            filePathCallback = null;
        }
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
