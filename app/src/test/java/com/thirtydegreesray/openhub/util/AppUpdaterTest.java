package com.thirtydegreesray.openhub.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import com.google.gson.Gson;
import com.thirtydegreesray.openhub.http.GitHubApi;
import com.thirtydegreesray.openhub.http.ReleaseService;
import com.thirtydegreesray.openhub.mvp.model.Release;
import com.thirtydegreesray.openhub.mvp.model.ReleaseAsset;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.ResponseBody;
import retrofit2.Retrofit;
import retrofit2.adapter.rxjava3.RxJava3CallAdapterFactory;
import retrofit2.converter.gson.GsonConverterFactory;

public class AppUpdaterTest {

    @Test
    public void 未找到发行时只对仍可公开访问的仓库提示暂无发行() {
        AtomicInteger publicRepoChecks = new AtomicInteger();
        assertTrue(AppUpdater.lookupLatestRelease(releaseService(404, 200, publicRepoChecks)).blockingGet().isEmpty());
        assertEquals(1, publicRepoChecks.get());
        AppUpdater.lookupLatestRelease(releaseService(404, 404, publicRepoChecks)).test()
                .awaitDone(5, TimeUnit.SECONDS)
                .assertError(error -> error instanceof GitHubApi.ApiException api && api.code == 404);
        assertEquals(2, publicRepoChecks.get());
        Release latest = AppUpdater.lookupLatestRelease(releaseService(200, 404, publicRepoChecks))
                .blockingGet().orElseThrow();
        assertEquals("v3.19.0", latest.getTagName());
        AppUpdater.lookupLatestRelease(releaseService(204, 200, publicRepoChecks)).test()
                .awaitDone(5, TimeUnit.SECONDS).assertError(IOException.class);
        for (int code : new int[]{403, 429, 500, 504}) {
            AppUpdater.lookupLatestRelease(releaseService(code, 200, publicRepoChecks)).test()
                    .awaitDone(5, TimeUnit.SECONDS)
                    .assertError(error -> error instanceof GitHubApi.ApiException api && api.code == code);
        }
        assertEquals(2, publicRepoChecks.get());
    }

    private static ReleaseService releaseService(int latestCode, int repositoryCode, AtomicInteger repositoryChecks) {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            var request = chain.request();
            assertNull(request.header("Authorization"));
            assertNull(request.url().query());
            assertTrue(request.cacheControl().noStore());
            String path = request.url().encodedPath();
            int code;
            String json;
            if (path.equals("/repos/OrekiDawson/OpenHub/releases/latest")) {
                code = latestCode;
                json = """
                        {"tag_name":"v3.19.0"}
                        """;
            } else {
                assertEquals("/repos/OrekiDawson/OpenHub", path);
                repositoryChecks.incrementAndGet();
                code = repositoryCode;
                json = """
                        {"full_name":"OrekiDawson/OpenHub","private":false}
                        """;
            }
            return new okhttp3.Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(code).message("Fixture").body(ResponseBody.create(json, MediaType.get("application/json"))).build();
        }).build();
        return new Retrofit.Builder().baseUrl("https://api.github.com/").client(client)
                .addConverterFactory(GsonConverterFactory.create())
                .addCallAdapterFactory(RxJava3CallAdapterFactory.create())
                .build().create(ReleaseService.class);
    }

    @Test
    public void 更新源与偏好记录绑定独立仓库() throws Exception {
        assertEquals("OrekiDawson", AppUpdater.OWNER);
        assertEquals("OpenHub", AppUpdater.REPO);
        for (String fieldName : new String[]{"PREF_SKIPPED", "PREF_LAST_CHECK"}) {
            java.lang.reflect.Field field = AppUpdater.class.getDeclaredField(fieldName);
            field.setAccessible(true);
            assertTrue(((String) field.get(null)).endsWith(".OrekiDawson/OpenHub"));
        }
    }

    @Test
    public void 缺少发行链接时回退到本项目() throws Exception {
        java.lang.reflect.Method method = AppUpdater.class.getDeclaredMethod(
                "releaseUrl", com.thirtydegreesray.openhub.mvp.model.Release.class);
        method.setAccessible(true);
        com.thirtydegreesray.openhub.mvp.model.Release release =
                new com.thirtydegreesray.openhub.mvp.model.Release();
        assertEquals("https://github.com/OrekiDawson/OpenHub/releases/latest", method.invoke(null, release));
    }

    @Test
    public void 更新选择与安装变体一致的发行包() {
        Release release = new Release();
        release.setTagName("v3.19.0");
        ReleaseAsset normal = asset("app-normal-release.apk", "github.com/OrekiDawson/OpenHub", "v3.19.0", "a".repeat(64));
        ReleaseAsset fullName = asset("app-fullName-release.apk", "github.com/OrekiDawson/OpenHub", "v3.19.0", "b".repeat(64));
        release.setAssets(List.of(fullName, normal));

        assertSame(normal, AppUpdater.findApk(release, "normal"));
        assertSame(fullName, AppUpdater.findApk(release, "fullName"));
        assertNull(AppUpdater.findApk(release, "unknown"));
    }

    @Test
    public void 缺少校验或来源不符时不直接下载发行包() {
        String name = "app-normal-release.apk";
        String project = "github.com/OrekiDawson/OpenHub";
        String tag = "v3.19.0";
        String digest = "a".repeat(64);
        Release release = new Release();
        release.setTagName(tag);
        release.setAssets(List.of(
                asset(name, project, tag, "invalid"),
                asset(name, "github.com/other/OpenHub", tag, digest),
                asset(name, "example.test/OrekiDawson/OpenHub", tag, digest),
                asset(name, project, "v3.20.0", digest),
                asset("app-fullName-release.apk", project, tag, digest)));
        assertNull(AppUpdater.findApk(release, "normal"));

        release.setAssets(List.of(asset(name, project, tag, digest)));
        release.setPreRelease(true);
        assertNull(AppUpdater.findApk(release, "normal"));
        release.setPreRelease(false);
        release.setDraft(true);
        assertNull(AppUpdater.findApk(release, "normal"));
    }

    private static ReleaseAsset asset(String name, String project, String tag, String digest) {
        return new Gson().fromJson("""
                {"name":"%s","state":"uploaded","digest":"sha256:%s",
                "browser_download_url":"https://%s/releases/download/%s/%s"}
                """.formatted(name, digest, project, tag, name), ReleaseAsset.class);
    }

    @Test
    public void releasesAreNewerThanTheirTestBuilds() {
        assertTrue(AppUpdater.compare("3.5.0", "3.4.1") > 0);
        assertTrue(AppUpdater.compare("3.4.1", "3.4.1-tears.9") > 0);
        assertTrue(AppUpdater.compare("3.5.0-tears.10", "3.5.0-tears.9") > 0);
        assertTrue(AppUpdater.compare("3.10.0", "3.9.9") > 0);
        assertEquals(0, AppUpdater.compare("3.5", "3.5.0"));
        assertTrue(AppUpdater.compare("3.4.2-tears.1", "3.5.0") < 0);
    }
}
