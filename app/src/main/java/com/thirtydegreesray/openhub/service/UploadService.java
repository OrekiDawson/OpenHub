package com.thirtydegreesray.openhub.service;

import androidx.core.content.IntentCompat;
import com.thirtydegreesray.openhub.http.core.FreshTokenInterceptor;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.format.Formatter;
import android.webkit.MimeTypeMap;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.thirtydegreesray.openhub.AppConfig;
import com.thirtydegreesray.openhub.AppData;
import com.thirtydegreesray.openhub.R;
import com.thirtydegreesray.openhub.dao.AuthUser;
import com.thirtydegreesray.openhub.http.GitHubApi;
import com.thirtydegreesray.openhub.mvp.model.Release;
import com.thirtydegreesray.openhub.mvp.model.UploadItem;
import com.thirtydegreesray.openhub.ui.activity.ReleaseInfoActivity;
import com.thirtydegreesray.openhub.util.BundleHelper;
import com.thirtydegreesray.openhub.util.Checksums;
import com.thirtydegreesray.openhub.util.ContentFiles;
import com.thirtydegreesray.openhub.util.ErrorTexts;
import com.thirtydegreesray.openhub.util.ReleaseChanges;
import com.thirtydegreesray.openhub.util.ReleaseChecksums;
import com.thirtydegreesray.openhub.util.StringUtils;
import com.thirtydegreesray.openhub.util.TokenRefresher;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.thirtydegreesray.openhub.util.Toasts;
import io.reactivex.rxjava3.schedulers.Schedulers;
import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.BufferedSink;
import okio.ByteString;

/**
 * Uploads release assets to uploads.github.com in the background.
 *
 * A job is a set of files for one release. Files go up one after another with a
 * progress notification; network errors are retried with backoff, and a half-uploaded
 * asset left behind by a broken connection is removed before the next attempt
 * (GitHub refuses a second asset with the same name). With "publish" set, the draft
 * release is published only after every file arrived, which is the only order that
 * works with immutable releases (assets cannot change after publishing).
 */
public class UploadService extends Service {

    private static final String ACTION_START = "openhub.upload.START";
    private static final String ACTION_CANCEL = "openhub.upload.CANCEL";
    private static final String EXTRA_ID = "id";

    private static final String CHANNEL_ID = "uploads";
    private static final int FOREGROUND_ID = 0x0D1;
    private static final int MAX_RETRIES = 5;
    private static final int MAX_REDIRECTS = 5;
    private static final long MAX_BACKOFF_MS = 30_000;
    private static final long PROGRESS_INTERVAL_MS = 500;
    private static final int BUFFER_SIZE = 64 * 1024;

    private static final AtomicInteger NEXT_ID = new AtomicInteger(5000);

    private record UploadSession(String id, String loginId) {}
    private record UploadRequestScope(UploadSession session, String host) {}

    private final Map<Integer, Job> jobs = new ConcurrentHashMap<>();
    private ExecutorService executor;
    private OkHttpClient client;
    private NotificationManager notificationManager;
    private Handler mainHandler;
    private boolean destroyed;

    /**
     * @param publish    publish the (draft) release once all files are uploaded
     * @param makeLatest "true" / "false" for the publish call, null to leave it to GitHub
     */
    public static void start(@NonNull Context context, @NonNull String owner, @NonNull String repo,
                             @NonNull Release release, @NonNull ArrayList<UploadItem> items,
                             boolean publish, @Nullable String makeLatest) {
        start(context, owner, repo, release, items, publish, makeLatest, false);
    }

    /**
     * @param checksums after the uploads (and before publishing), write the release's
     *                  SHA256SUMS file from the checksums GitHub keeps for its files
     */
    public static void start(@NonNull Context context, @NonNull String owner, @NonNull String repo,
                             @NonNull Release release, @NonNull ArrayList<UploadItem> items,
                             boolean publish, @Nullable String makeLatest, boolean checksums) {
        AppData.AuthSession session = AppData.INSTANCE.getAuthSession();
        AuthUser account = session.account();
        Intent intent = new Intent(context, UploadService.class)
                .setAction(ACTION_START)
                .putExtras(BundleHelper.builder()
                        .put("owner", owner)
                        .put("repo", repo)
                        .put("releaseId", release.getId())
                        .put("tag", release.getTagName())
                        .put("loginId", account == null ? null : account.getLoginId())
                        .put("sessionId", session.id())
                        .putParcelableList("items", items)
                        .put("publish", publish)
                        .put("makeLatest", makeLatest)
                        .put("checksums", checksums)
                        .build());
        ContentFiles.grantRead(intent, items);
        ContextCompat.startForegroundService(context, intent);
    }

    /** Only (re)writes the SHA256SUMS file of a release, with no files to upload. */
    public static void writeChecksums(@NonNull Context context, @NonNull String owner,
                                      @NonNull String repo, @NonNull Release release) {
        start(context, owner, repo, release, new ArrayList<>(), false, null, true);
    }

    private static final String PREF_CHECKSUMS = "releaseChecksums";

    /** The "Add a SHA256SUMS file" choice, remembered for the next upload. */
    public static boolean checksumsWanted(@NonNull Context context) {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext())
                .getBoolean(PREF_CHECKSUMS, false);
    }

    public static void setChecksumsWanted(@NonNull Context context, boolean wanted) {
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext())
                .edit().putBoolean(PREF_CHECKSUMS, wanted).apply();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mainHandler = new Handler(Looper.getMainLooper());
        notificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        // One upload at a time: parallel uploads only split the same uplink.
        executor = Executors.newSingleThreadExecutor();
        client = new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    for (int redirects = 0; ; redirects++) {
                        Response response = chain.proceed(request);
                        Request next;
                        try {
                            next = redirectedRequest(response);
                            if (next != null && redirects == MAX_REDIRECTS) {
                                throw new FatalUploadException("Too many GitHub release redirects");
                            }
                        } catch (IOException error) {
                            response.close();
                            throw error;
                        }
                        if (next == null) return response;
                        response.close();
                        request = next;
                    }
                })
                .addNetworkInterceptor(chain -> {
                    Request request = chain.request();
                    UploadRequestScope scope = request.tag(UploadRequestScope.class);
                    if (scope == null || !isReleaseHost(request.url(), scope.host())) {
                        throw new FatalUploadException("Invalid GitHub release endpoint");
                    }
                    requireAccount(scope.session());
                    return chain.proceed(request);
                })
                // only GitHub's own certificates carry the sign-in (TlsGuard)
                .addNetworkInterceptor(com.thirtydegreesray.openhub.util.TlsGuard.INSTANCE)
                .addInterceptor(FreshTokenInterceptor.INSTANCE)
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                // GitHub processes the file before it answers
                .readTimeout(300, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .followRedirects(false)
                .build();
        createChannel();
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        enterForeground();
        if (intent == null) {
            stopIfIdle();
            return START_NOT_STICKY;
        }
        if (ACTION_CANCEL.equals(intent.getAction())) {
            Job job = jobs.get(intent.getIntExtra(EXTRA_ID, -1));
            if (job != null) job.cancel();
            stopIfIdle();
        } else if (ACTION_START.equals(intent.getAction())) {
            Job job = Job.from(NEXT_ID.getAndIncrement(), intent);
            if (job == null) {
                stopIfIdle();
            } else {
                jobs.put(job.id, job);
                updateForeground();
                notifyQueued(job);
                executor.execute(new UploadTask(job));
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onTimeout(int startId, int foregroundServiceType) {
        cancelTransfers();
        stopSelf();
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        cancelTransfers();
        List<Runnable> pending = executor.shutdownNow();
        if (!pending.isEmpty()) {
            Schedulers.io().scheduleDirect(() -> {
                for (Runnable task : pending) {
                    Job job = ((UploadTask) task).job;
                    notificationManager.cancel(job.id);
                    releaseJob(job);
                }
            });
        }
        super.onDestroy();
    }

    private void cancelTransfers() {
        for (Job job : jobs.values()) {
            job.stopping = true;
            job.cancel();
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------------------------------------------------------------------------
    // Job
    private final class UploadTask implements Runnable {
        private final Job job;

        UploadTask(Job job) {
            this.job = job;
        }

        @Override
        public void run() {
            runJob(job);
        }
    }
    // ---------------------------------------------------------------------------------

    private static class Job {
        final int id;
        String owner;
        String repo;
        String releaseId;
        String tag;
        UploadSession session;
        ArrayList<UploadItem> items;
        boolean publish;
        String makeLatest;
        boolean checksums;

        volatile boolean cancelled;
        volatile boolean stopping;
        volatile Call call;
        int index;
        long written;
        String sentDigest;
        boolean uploadStarted;
        long total = -1;
        long lastNotify;

        Job(int id) {
            this.id = id;
        }

        @Nullable
        static Job from(int id, @NonNull Intent intent) {
            Job job = new Job(id);
            job.owner = intent.getStringExtra("owner");
            job.repo = intent.getStringExtra("repo");
            job.releaseId = intent.getStringExtra("releaseId");
            job.tag = intent.getStringExtra("tag");
            job.session = new UploadSession(intent.getStringExtra("sessionId"), intent.getStringExtra("loginId"));
            job.items = IntentCompat.getParcelableArrayListExtra(intent, "items", UploadItem.class);
            job.publish = intent.getBooleanExtra("publish", false);
            job.makeLatest = intent.getStringExtra("makeLatest");
            job.checksums = intent.getBooleanExtra("checksums", false);
            if (!validReleaseTarget(job.owner, job.repo, job.releaseId) || job.items == null) {
                return null;
            }
            return job;
        }

        String label() {
            return StringUtils.isBlank(tag) ? owner + "/" + repo : owner + "/" + repo + " " + tag;
        }

        void cancel() {
            cancelled = true;
            Call c = call;
            if (c != null) c.cancel();
        }
    }

    private static class CancelledException extends IOException {
        CancelledException() {
            this(null);
        }

        CancelledException(@Nullable String message) {
            super(message);
        }
    }

    /** An error that a retry cannot fix (bad name, no permission, immutable release...). */
    private static class FatalUploadException extends IOException {
        FatalUploadException(String message) {
            super(message);
        }
    }

    private static class UploadNameConflict extends IOException {
        UploadNameConflict(String message) {
            super(message);
        }
    }

    private void runJob(@NonNull Job job) {
        List<String> failures = new ArrayList<>();
        int uploaded = 0;
        try {
            if (job.cancelled) throw new CancelledException();
            requireAccount(job.session);
            for (job.index = 0; job.index < job.items.size(); job.index++) {
                if (job.cancelled) throw new CancelledException();
                UploadItem item = job.items.get(job.index);
                try {
                    uploadWithRetry(job, item);
                    uploaded++;
                } catch (CancelledException e) {
                    throw e;
                } catch (Exception e) {
                    failures.add(item.getName() + ": " + reason(e));
                }
            }

            String checksumNote = null;
            if (job.checksums) {
                if (job.cancelled) throw new CancelledException();
                try {
                    checksumNote = writeChecksums(job);
                } catch (CancelledException e) {
                    throw e;
                } catch (Exception e) {
                    failures.add(getString(R.string.checksums_failed, reason(e)));
                }
            }

            String published = null;
            if (job.cancelled) throw new CancelledException();
            if (job.publish) {
                if (failures.isEmpty()) {
                    try {
                        publish(job);
                        published = getString(R.string.upload_release_published);
                    } catch (CancelledException e) {
                        throw e;
                    } catch (Exception e) {
                        failures.add(getString(R.string.upload_publish_failed, reason(e)));
                    }
                } else {
                    published = getString(R.string.upload_kept_draft);
                }
            }
            if (job.cancelled) throw new CancelledException();
            notifyFinished(job, uploaded, failures, published, checksumNote);
        } catch (CancelledException e) {
            notificationManager.cancel(job.id);
            toast(e.getMessage() == null ? getString(R.string.upload_cancelled) : e.getMessage(), false);
        } finally {
            if (uploaded > 0 || job.publish || job.checksums) ReleaseChanges.markChanged();
            releaseJob(job);
            mainHandler.post(() -> {
                if (destroyed) return;
                updateForeground();
                stopIfIdle();
            });
        }
    }

    private void releaseJob(@NonNull Job job) {
        for (UploadItem item : job.items) {
            ContentFiles.releaseReadAccess(this, Uri.parse(item.getUri()));
        }
        jobs.remove(job.id);
    }

    private void uploadWithRetry(@NonNull Job job, @NonNull UploadItem item)
            throws IOException, InterruptedException {
        File temp = null;
        job.uploadStarted = false;
        try {
            long size = item.getSize();
            if (size < 0) {
                // GitHub needs Content-Length; the provider did not say, so copy first.
                temp = copyToCache(job, item);
                size = temp.length();
            }
            int failures = 0;
            String recoveryId = null;
            boolean nameConflict = false;
            HttpUrl uploadUrl = null;
            while (true) {
                if (job.cancelled) throw new CancelledException();
                try {
                    // 查询地址失败时尚未发送文件，不应处理其他客户端的同名资产。
                    if (job.uploadStarted) {
                        if (recoveryId == null) {
                            JsonObject candidate = findAsset(job, item.getName(), false);
                            if (candidate != null) recoveryId = candidate.get("id").getAsString();
                            else if (nameConflict) {
                                throw new FatalUploadException(getString(R.string.upload_name_exists, item.getName()));
                            }
                        }
                        if (recoveryId != null && recoverAsset(job, item, size, temp, recoveryId, nameConflict)) return;
                        recoveryId = null;
                    }
                    nameConflict = false;
                    if (uploadUrl == null) uploadUrl = resolveUploadUrl(job);
                    upload(job, item, size, temp, uploadUrl);
                    return;
                } catch (CancelledException | FatalUploadException e) {
                    if (job.uploadStarted && job.cancelled && !job.stopping) {
                        removeBrokenAssetQuietly(job, item.getName());
                    }
                    throw e;
                } catch (IOException e) {
                    if (job.cancelled) {
                        if (job.uploadStarted && !job.stopping) removeBrokenAssetQuietly(job, item.getName());
                        throw new CancelledException();
                    }
                    if (e instanceof UploadNameConflict) nameConflict = true;
                    failures++;
                    if (failures > MAX_RETRIES) throw e;
                    long backoff = Math.min(MAX_BACKOFF_MS, 1000L << Math.min(failures, 5));
                    notifyProgress(job, item, getString(R.string.upload_retrying,
                            failures, MAX_RETRIES, backoff / 1000));
                    long until = System.currentTimeMillis() + backoff;
                    while (System.currentTimeMillis() < until) {
                        if (job.cancelled) throw new CancelledException();
                        Thread.sleep(250);
                    }
                }
            }
        } finally {
            if (temp != null) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        }
    }

    private void upload(@NonNull Job job, @NonNull UploadItem item, long size, @Nullable File source,
                        @NonNull HttpUrl uploadUrl)
            throws IOException {
        job.written = 0;
        job.sentDigest = null;
        job.total = size;
        notifyProgress(job, item, progressText(job));
        HttpUrl url = uploadUrl.newBuilder().addQueryParameter("name", item.getName()).build();

        MediaType mediaType = MediaType.parse(mimeTypeOf(item.getName()));
        RequestBody body = new RequestBody() {
            @Override
            public MediaType contentType() {
                return mediaType;
            }

            @Override
            public long contentLength() {
                return size;
            }

            @Override
            public boolean isOneShot() {
                return true;
            }

            @Override
            public void writeTo(@NonNull BufferedSink sink) throws IOException {
                if (job.cancelled) throw new CancelledException();
                job.uploadStarted = true;
                job.written = 0;
                job.sentDigest = null;
                MessageDigest digest;
                try {
                    digest = MessageDigest.getInstance("SHA-256");
                } catch (NoSuchAlgorithmException error) {
                    throw new IOException(error);
                }
                byte[] buffer = new byte[BUFFER_SIZE];
                try (InputStream in = new DigestInputStream(open(item, source), digest)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        if (job.cancelled) throw new CancelledException();
                        sink.write(buffer, 0, read);
                        job.written += read;
                        long now = System.currentTimeMillis();
                        if (now - job.lastNotify >= PROGRESS_INTERVAL_MS) {
                            job.lastNotify = now;
                            notifyProgress(job, item, progressText(job));
                        }
                    }
                }
                if (job.written != size) {
                    throw new FatalUploadException(getString(R.string.upload_size_changed));
                }
                job.sentDigest = ByteString.of(digest.digest()).hex();
            }
        };

        Request request = new Request.Builder().url(url).post(body).build();
        try (Response response = execute(job, request)) {
            int code = response.code();
            if (response.isSuccessful()) {
                notifyProgress(job, item, getString(R.string.upload_processing));
                return;
            }
            String message = errorText(response);
            if (code == 408 || code == 429 || code >= 500) throw new IOException(message);
            if (code == 422 && message.contains("already exists")) throw new UploadNameConflict(message);
            throw new FatalUploadException(message);
        } finally {
            job.call = null;
        }
    }

    private Response execute(@NonNull Job job, @NonNull Request request) throws IOException {
        return execute(job, request, false);
    }

    private Response execute(@NonNull Job job, @NonNull Request request, boolean allowUserCancellationCleanup)
            throws IOException {
        if (job.stopping || (job.cancelled && !allowUserCancellationCleanup)) throw new CancelledException();
        Request scoped = request.newBuilder().tag(UploadRequestScope.class,
                new UploadRequestScope(job.session, request.url().host())).build();
        Call call = client.newCall(authorizedRequest(scoped, requireAccount(job.session)));
        job.call = call;
        if (job.stopping || (job.cancelled && !allowUserCancellationCleanup)) call.cancel();
        return call.execute();
    }

    @Nullable
    private JsonObject readAsset(@NonNull Job job, @NonNull String id, boolean allowUserCancellationCleanup)
            throws IOException {
        Request request = new Request.Builder().url(assetUrl(job, id)).build();
        try (Response response = execute(job, request, allowUserCancellationCleanup)) {
            if (response.code() == 404) return null;
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) throw new IOException(errorText(response));
            return JsonParser.parseString(body.string()).getAsJsonObject();
        }
    }

    /** Returns true when the previous upload already completed. */
    private boolean recoverAsset(@NonNull Job job, @NonNull UploadItem item, long size, @Nullable File source,
                                 @NonNull String id, boolean nameConflict)
            throws IOException {
        JsonObject asset = readAsset(job, id, false);
        String name = item.getName();
        if (asset == null || !name.equals(asset.get("name").getAsString())) {
            if (nameConflict) throw new FatalUploadException(getString(R.string.upload_name_exists, name));
            return false;
        }
        String state = asset.get("state").getAsString();
        if ("starter".equals(state)) {
            deleteAsset(job, id, false);
            return false;
        }
        if ("uploaded".equals(state) && asset.get("size").getAsLong() == size) {
            String remoteDigest = Checksums.sha256Of(digestOf(asset));
            // 已上传的资产可能稍后才有摘要。由同一个重试预算按 ID 复查，不重传。
            if (remoteDigest == null) throw new IOException(getString(R.string.upload_recovery_unverified));
            if (job.sentDigest != null) {
                if (remoteDigest.equals(job.sentDigest)) return true;
            } else {
                try (InputStream input = open(item, source)) {
                    if (remoteDigest.equals(Checksums.sha256(input, () -> job.cancelled))) return true;
                }
            }
        }
        throw new FatalUploadException(getString(R.string.upload_name_exists, name));
    }

    @NonNull
    private InputStream open(@NonNull UploadItem item, @Nullable File source) throws IOException {
        if (source != null) return new FileInputStream(source);
        try {
            InputStream in = getContentResolver().openInputStream(Uri.parse(item.getUri()));
            if (in == null) throw new FatalUploadException(getString(R.string.upload_cannot_read));
            return in;
        } catch (SecurityException e) {
            throw new FatalUploadException(getString(R.string.upload_cannot_read));
        }
    }

    @NonNull
    private File copyToCache(@NonNull Job job, @NonNull UploadItem item) throws IOException {
        notifyProgress(job, item, getString(R.string.upload_preparing));
        File dir = new File(getCacheDir(), "uploads");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create " + dir);
        File file = new File(dir, job.id + "-" + job.index);
        byte[] buffer = new byte[BUFFER_SIZE];
        try (InputStream in = open(item, null); OutputStream out = new FileOutputStream(file)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (job.cancelled) throw new CancelledException();
                out.write(buffer, 0, read);
            }
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            throw e;
        }
        return file;
    }

    // ---------------------------------------------------------------------------------
    // GitHub API (plain OkHttp: the service may outlive the screens that started it)
    // ---------------------------------------------------------------------------------

    @NonNull
    private String requireAccount(@NonNull UploadSession session) throws CancelledException {
        AppData.AuthSession selected = AppData.INSTANCE.getAuthSession();
        String token = selected.id().equals(session.id()) ? tokenForAccount(session.loginId(), selected.account()) : null;
        if (token == null || TokenRefresher.isRefused(session.loginId())) {
            throw new CancelledException(getString(R.string.upload_account_changed));
        }
        return token;
    }

    @VisibleForTesting
    @Nullable
    static String tokenForAccount(@Nullable String loginId, @Nullable AuthUser selected) {
        if (StringUtils.isBlank(loginId) || selected == null || !loginId.equals(selected.getLoginId())) return null;
        String token = selected.getAccessToken();
        return StringUtils.isBlank(token) ? null : token;
    }

    @VisibleForTesting
    static Request authorizedRequest(@NonNull Request request, @NonNull String token) throws IOException {
        HttpUrl url = request.url();
        if (!isReleaseHost(url, url.host())) {
            throw new FatalUploadException("Invalid GitHub release endpoint");
        }
        return request.newBuilder().header("Accept", "application/vnd.github+json").header("User-Agent", "OpenHub")
                .header(AppConfig.GITHUB_API_VERSION_HEADER, AppConfig.GITHUB_API_VERSION)
                .header("Authorization", token.startsWith("Basic") ? token : "token " + token)
                .build();
    }

    @VisibleForTesting
    static boolean isReleaseHost(@NonNull HttpUrl url, @NonNull String originalHost) {
        return url.isHttps() && url.port() == 443 && url.username().isEmpty() && url.password().isEmpty()
                && url.host().equals(originalHost)
                && ("api.github.com".equals(originalHost) || "uploads.github.com".equals(originalHost));
    }

    @VisibleForTesting
    @Nullable
    static Request redirectedRequest(@NonNull Response response) throws IOException {
        Request request = response.request();
        int code = response.code();
        if (code != 301 && code != 302 && code != 307 && code != 308
                && !(code == 303 && "GET".equals(request.method()))) {
            return null;
        }
        String location = response.header("Location");
        HttpUrl target = location == null ? null : request.url().resolve(location);
        if (target == null || !isReleaseHost(target, request.url().host())) {
            throw new FatalUploadException("Invalid GitHub release redirect");
        }
        if ("POST".equals(request.method()) && "uploads.github.com".equals(request.url().host())) {
            throw new FatalUploadException("GitHub redirected the release asset upload");
        }
        return request.newBuilder().url(target).build();
    }

    private static boolean validReleaseTarget(String owner, String repo, String releaseId) {
        return owner != null && owner.matches("[A-Za-z0-9-]+") && repo != null && repo.matches("[A-Za-z0-9_.-]+")
                && !".".equals(repo) && !"..".equals(repo) && releaseId != null && releaseId.matches("[0-9]+");
    }

    private HttpUrl resolveUploadUrl(@NonNull Job job) throws IOException {
        Request request = new Request.Builder().url(api(job, "releases/" + job.releaseId)).build();
        try (Response response = execute(job, request)) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) {
                int code = response.code();
                String message = errorText(response);
                if (code == 408 || code == 429 || code >= 500) throw new IOException(message);
                throw new FatalUploadException(message);
            }
            JsonElement release = JsonParser.parseReader(body.charStream());
            JsonElement template = release.isJsonObject() ? release.getAsJsonObject().get("upload_url") : null;
            String address = template != null && template.isJsonPrimitive() && template.getAsJsonPrimitive().isString()
                    ? template.getAsString() : null;
            return validatedUploadUrl(address, job.releaseId);
        } catch (JsonParseException error) {
            throw new FatalUploadException("Invalid GitHub release response");
        } finally {
            job.call = null;
        }
    }

    @VisibleForTesting
    static HttpUrl validatedUploadUrl(@Nullable String template, @NonNull String releaseId) throws IOException {
        String suffix = "{?name,label}";
        HttpUrl url = template == null ? null : HttpUrl.parse(template.endsWith(suffix)
                ? template.substring(0, template.length() - suffix.length()) : template);
        if (url == null || !isReleaseHost(url, "uploads.github.com") || url.query() != null || url.fragment() != null) {
            throw new FatalUploadException("Invalid GitHub release upload URL");
        }
        List<String> path = url.pathSegments();
        boolean repositoryNamePath = path.size() == 6 && "repos".equals(path.get(0))
                && validReleaseTarget(path.get(1), path.get(2), releaseId);
        boolean repositoryIdPath = path.size() == 5 && "repositories".equals(path.get(0))
                && path.get(1).matches("[0-9]+");
        if ((!repositoryNamePath && !repositoryIdPath)
                || !path.subList(path.size() - 3, path.size()).equals(List.of("releases", releaseId, "assets"))) {
            throw new FatalUploadException("Invalid GitHub release upload URL");
        }
        return url;
    }

    private String assetUrl(@NonNull Job job, @NonNull String id) throws IOException {
        if (!id.matches("[0-9]+")) throw new FatalUploadException("Invalid release asset ID");
        return api(job, "releases/assets/" + id);
    }

    @NonNull
    private String api(@NonNull Job job, @NonNull String path) {
        return AppConfig.GITHUB_API_BASE_URL + "repos/" + job.owner + "/" + job.repo + "/" + path;
    }

    /** Every asset of the release (a release has at most 1000; GitHub pages them by 100). */
    @NonNull
    private List<JsonObject> listAssets(@NonNull Job job, boolean allowUserCancellationCleanup) throws IOException {
        List<JsonObject> result = new ArrayList<>();
        for (int page = 1; page <= 10; page++) {
            Request request = new Request.Builder()
                    .url(api(job, "releases/" + job.releaseId + "/assets?per_page=100&page=" + page))
                    .header("Cache-Control", "no-cache").build();
            int count;
            try (Response response = execute(job, request, allowUserCancellationCleanup)) {
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null) throw new IOException(errorText(response));
                JsonArray assets = JsonParser.parseString(body.string()).getAsJsonArray();
                count = assets.size();
                for (JsonElement element : assets) result.add(element.getAsJsonObject());
            }
            if (count < 100) break;
        }
        return result;
    }

    /** Assets of the release by name; the upload may have half-created one. */
    @Nullable
    private JsonObject findAsset(@NonNull Job job, @NonNull String name, boolean allowUserCancellationCleanup)
            throws IOException {
        for (JsonObject asset : listAssets(job, allowUserCancellationCleanup)) {
            if (name.equals(asset.get("name").getAsString())) return asset;
        }
        return null;
    }

    @Nullable
    private static String digestOf(@NonNull JsonObject asset) {
        JsonElement digest = asset.get("digest");
        return digest == null || digest.isJsonNull() ? null : digest.getAsString();
    }

    /**
     * Writes (replaces) the SHA256SUMS file of the release from the checksums GitHub keeps
     * for every uploaded file, and returns the line for the result notification.
     */
    @NonNull
    private String writeChecksums(@NonNull Job job) throws IOException, InterruptedException {
        Set<String> justUploaded = new HashSet<>();
        for (UploadItem item : job.items) justUploaded.add(item.getName());
        List<JsonObject> assets = listAssets(job, false);
        // GitHub may need a moment to list the checksum of a file it has just received
        for (int attempt = 0; attempt < 3 && missesNewDigest(assets, justUploaded); attempt++) {
            Thread.sleep(2000);
            if (job.cancelled) throw new CancelledException();
            assets = listAssets(job, false);
        }

        Map<String, String> digests = new LinkedHashMap<>();
        List<ReleaseChecksumReplacement.Asset> checksumAssets = new ArrayList<>();
        for (JsonObject asset : assets) {
            ReleaseChecksumReplacement.Asset loaded = checksumAsset(asset);
            if (ReleaseChecksums.FILE_NAME.equals(loaded.name()) || ReleaseChecksumReplacement.isReplacementAsset(loaded)) {
                checksumAssets.add(loaded);
            } else if (loaded.uploaded()) {
                digests.put(loaded.name(), loaded.digest());
            }
        }
        ReleaseChecksums.Result sums = ReleaseChecksums.build(digests);
        if (sums.count == 0) return getString(R.string.checksums_nothing);

        HttpUrl url = resolveUploadUrl(job);
        ReleaseChecksumReplacement.replace(checksumAssets, sums.text.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                new ReleaseChecksumReplacement.Store() {
                    @Override
                    public ReleaseChecksumReplacement.Asset upload(String name, String label, byte[] content)
                            throws IOException {
                        HttpUrl uploadUrl = url.newBuilder().addQueryParameter("name", name)
                                .addQueryParameter("label", label).build();
                        Request request = new Request.Builder().url(uploadUrl)
                                .post(RequestBody.create(content, MediaType.parse("text/plain"))).build();
                        return executeChecksumMutation(job, request);
                    }

                    @Override
                    public ReleaseChecksumReplacement.Asset rename(ReleaseChecksumReplacement.Asset asset,
                                                                     String name, String label) throws IOException {
                        JsonObject latest = readAsset(job, asset.id(), false);
                        if (latest == null || !asset.equals(checksumAsset(latest))) {
                            throw new IOException("Checksum asset changed before renaming");
                        }
                        JsonObject change = new JsonObject();
                        change.addProperty("name", name);
                        change.addProperty("label", label);
                        Request request = new Request.Builder()
                                .url(assetUrl(job, asset.id()))
                                .patch(RequestBody.create(change.toString(), MediaType.parse("application/json"))).build();
                        return executeChecksumMutation(job, request);
                    }

                    @Override
                    public void delete(ReleaseChecksumReplacement.Asset asset) throws IOException {
                        JsonObject latest = readAsset(job, asset.id(), false);
                        if (latest == null) return;
                        if (!asset.equals(checksumAsset(latest))) {
                            throw new IOException("Checksum asset changed before cleanup");
                        }
                        deleteAsset(job, asset.id(), false);
                    }
                });
        String note = getResources().getQuantityString(R.plurals.checksums_written, sums.count, sums.count);
        if (!sums.missing.isEmpty()) {
            note += " " + getString(R.string.checksums_missing, String.join(", ", sums.missing));
        }
        return note;
    }

    private ReleaseChecksumReplacement.Asset executeChecksumMutation(@NonNull Job job, @NonNull Request request)
            throws IOException {
        try (Response response = execute(job, request)) {
            ResponseBody body = response.body();
            if (!response.isSuccessful() || body == null) throw new IOException(errorText(response));
            return checksumAsset(JsonParser.parseString(body.string()).getAsJsonObject());
        }
    }

    private static ReleaseChecksumReplacement.Asset checksumAsset(@NonNull JsonObject asset) throws IOException {
        String id = asset.get("id").getAsString();
        if (!id.matches("[0-9]+")) throw new IOException("Invalid release asset ID");
        JsonElement label = asset.get("label");
        return new ReleaseChecksumReplacement.Asset(id, asset.get("name").getAsString(),
                label == null || label.isJsonNull() ? null : label.getAsString(),
                asset.get("state").getAsString(), digestOf(asset));
    }

    private static boolean missesNewDigest(@NonNull List<JsonObject> assets, @NonNull Set<String> names) {
        for (JsonObject asset : assets) {
            if (names.contains(asset.get("name").getAsString()) && digestOf(asset) == null) return true;
        }
        return false;
    }

    /** Deletes an asset with this name that never finished uploading. */
    private void deleteAsset(@NonNull Job job, @NonNull String id, boolean allowUserCancellationCleanup)
            throws IOException {
        Request request = new Request.Builder().url(assetUrl(job, id)).delete().build();
        try (Response response = execute(job, request, allowUserCancellationCleanup)) {
            if (!response.isSuccessful() && response.code() != 404) {
                throw new IOException(errorText(response));
            }
        }
    }

    private void removeBrokenAssetQuietly(@NonNull Job job, @NonNull String name) {
        try {
            JsonObject candidate = findAsset(job, name, true);
            if (candidate == null) return;
            String id = candidate.get("id").getAsString();
            JsonObject asset = readAsset(job, id, true);
            if (asset != null && name.equals(asset.get("name").getAsString())
                    && "starter".equals(asset.get("state").getAsString())) {
                deleteAsset(job, id, true);
            }
        } catch (Exception ignored) {
        }
    }

    private void publish(@NonNull Job job) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("draft", false);
        if (job.makeLatest != null) body.addProperty("make_latest", job.makeLatest);
        Request request = new Request.Builder()
                .url(api(job, "releases/" + job.releaseId))
                .patch(RequestBody.create(body.toString(), MediaType.parse("application/json")))
                .build();
        try (Response response = execute(job, request)) {
            if (!response.isSuccessful()) throw new IOException(errorText(response));
        }
    }

    @NonNull
    private static String errorText(@NonNull Response response) {
        String detail = null;
        try {
            ResponseBody body = response.body();
            if (body != null) detail = GitHubApi.errorMessage(body.string());
        } catch (Exception ignored) {
        }
        return "HTTP " + response.code() + (StringUtils.isBlank(detail) ? "" : ": " + detail);
    }

    // ---------------------------------------------------------------------------------
    // Notifications
    // ---------------------------------------------------------------------------------

    private void createChannel() {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                getString(R.string.upload_channel_name), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        notificationManager.createNotificationChannel(channel);
    }

    private void enterForeground() {
        Notification notification = buildForegroundNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(FOREGROUND_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(FOREGROUND_ID, notification);
        }
    }

    private Notification buildForegroundNotification() {
        int files = 0;
        for (Job job : jobs.values()) files += job.items.size() - job.index;
        files = Math.max(files, 1);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getResources().getQuantityString(R.plurals.uploads_active, files, files))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    private void updateForeground() {
        if (!jobs.isEmpty()) notificationManager.notify(FOREGROUND_ID, buildForegroundNotification());
    }

    private synchronized void stopIfIdle() {
        if (jobs.isEmpty()) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    private PendingIntent cancelIntent(@NonNull Job job) {
        Intent cancel = new Intent(this, UploadService.class)
                .setAction(ACTION_CANCEL)
                .putExtra(EXTRA_ID, job.id);
        return PendingIntent.getService(this, job.id, cancel,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent openReleaseIntent(@NonNull Job job) {
        Intent open = new Intent(this, ReleaseInfoActivity.class)
                .putExtras(BundleHelper.builder()
                        .put("owner", job.owner)
                        .put("repoName", job.repo)
                        .put("releaseId", job.releaseId)
                        .build())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this, job.id, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private void notifyQueued(@NonNull Job job) {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle(job.label())
                .setContentText(getString(R.string.upload_waiting))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setProgress(0, 0, true)
                .addAction(0, getString(R.string.cancel), cancelIntent(job));
        notificationManager.notify(job.id, builder.build());
    }

    private void notifyProgress(@NonNull Job job, @NonNull UploadItem item, @NonNull String text) {
        String title = job.items.size() > 1
                ? getString(R.string.upload_progress_title, job.index + 1, job.items.size(), item.getName())
                : item.getName();
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle(title)
                .setContentText(text)
                .setSubText(job.label())
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(0, getString(R.string.cancel), cancelIntent(job));
        if (job.total > 0) {
            builder.setProgress(100, (int) (job.written * 100 / job.total), false);
        } else {
            builder.setProgress(0, 0, true);
        }
        notificationManager.notify(job.id, builder.build());
    }

    private void notifyFinished(@NonNull Job job, int uploaded, @NonNull List<String> failures,
                                @Nullable String published, @Nullable String checksumNote) {
        boolean success = failures.isEmpty();
        StringBuilder text = new StringBuilder();
        // a SHA256SUMS-only job has no files to count
        if (!job.items.isEmpty()) {
            text.append(getResources().getQuantityString(R.plurals.upload_done, uploaded, uploaded));
        }
        if (checksumNote != null) {
            if (text.length() > 0) text.append(" ");
            text.append(checksumNote);
        }
        if (published != null) text.append(" ").append(published);
        for (String failure : failures) text.append("\n").append(failure);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(success ? android.R.drawable.stat_sys_upload_done
                        : android.R.drawable.stat_notify_error)
                .setContentTitle(success ? getString(R.string.upload_complete_title, job.label())
                        : getString(R.string.upload_failed_title, job.label()))
                .setContentText(text.toString())
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text.toString()))
                .setAutoCancel(true)
                .setContentIntent(openReleaseIntent(job))
                .addAction(0, getString(R.string.open_release), openReleaseIntent(job))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT);
        notificationManager.notify(job.id, builder.build());
        toast(success ? getString(R.string.upload_complete_title, job.label())
                : getString(R.string.upload_failed_title, job.label()), success);
    }

    private void toast(final String text, final boolean success) {
        mainHandler.post(() -> {
            if (success) {
                Toasts.success(getApplicationContext(), text, Toast.LENGTH_SHORT).show();
            } else {
                Toasts.error(getApplicationContext(), text, Toast.LENGTH_LONG).show();
            }
        });
    }

    // ---------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------

    @NonNull
    private String progressText(@NonNull Job job) {
        String done = Formatter.formatShortFileSize(this, job.written);
        if (job.total > 0) {
            int percent = (int) (job.written * 100 / job.total);
            return done + " / " + Formatter.formatShortFileSize(this, job.total) + "  (" + percent + "%)";
        }
        return done;
    }

    @NonNull
    private static String reason(@NonNull Exception e) {
        if (ErrorTexts.kind(e) != ErrorTexts.Kind.OTHER) return ErrorTexts.of(e);
        return StringUtils.isBlank(e.getMessage()) ? e.getClass().getSimpleName() : e.getMessage();
    }

    @NonNull
    static String mimeTypeOf(@NonNull String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".apk")) return "application/vnd.android.package-archive";
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) return "application/gzip";
        int dot = lower.lastIndexOf('.');
        if (dot >= 0 && dot < lower.length() - 1) {
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(lower.substring(dot + 1));
            if (mime != null) return mime;
        }
        return "application/octet-stream";
    }
}
