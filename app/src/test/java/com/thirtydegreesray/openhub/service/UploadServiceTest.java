package com.thirtydegreesray.openhub.service;

import com.thirtydegreesray.openhub.AppData;
import com.thirtydegreesray.openhub.dao.AuthUser;
import org.junit.Test;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class UploadServiceTest {
    @Test
    public void 只授权发起任务的账号并采用其最新令牌() {
        AuthUser first = account("first", "old-token");
        assertEquals("old-token", UploadService.tokenForAccount("first", first));
        assertNull(UploadService.tokenForAccount("first", account("second", "second-token")));
        assertNull(UploadService.tokenForAccount("first", null));
        assertNull(UploadService.tokenForAccount(null, first));
        assertNull(UploadService.tokenForAccount("first", account("first", "")));
        assertEquals("refreshed-token", UploadService.tokenForAccount("first", account("first", "refreshed-token")));
    }

    @Test
    public void 登录会话刷新后保留且切换后令旧任务失效() {
        AppData app = AppData.INSTANCE;
        AuthUser previous = app.getAuthUser();
        AuthUser first = account("first", "old-token");
        try {
            app.setAuthUser(first);
            var original = app.getAuthSession();
            app.replaceRefreshedAuthUser(original, account("first", "refreshed-token"));
            assertEquals("refreshed-token", app.getAccessToken());
            assertEquals(original.id(), app.getAuthSession().id());
            app.setAuthUser(account("first", "refreshed-token"));
            assertEquals(original.id(), app.getAuthSession().id());
            app.startAuthSession(account("first", "refreshed-token"));
            var signedInAgain = app.getAuthSession();
            assertNotEquals(original.id(), signedInAgain.id());
            app.setAuthUser(account("second", "second-token"));
            app.setAuthUser(first);
            assertNotEquals(original.id(), app.getAuthSession().id());
            assertNotEquals(signedInAgain.id(), app.getAuthSession().id());
            app.replaceRefreshedAuthUser(original, account("first", "obsolete-refresh"));
            assertEquals("old-token", app.getAccessToken());
        } finally {
            app.setAuthUser(previous);
        }
    }

    @Test
    public void 文件体只有在尚未开始发送时才允许跟随重定向() throws IOException {
        var transfer = new UploadService.AssetTransfer();
        var body = RequestBody.create("fixture", MediaType.get("text/plain"));
        var source = UploadService.releaseUploadUrl("owner", "old", "42");
        var original = new Request.Builder().url(source).header("Expect", "100-continue")
                .tag(UploadService.AssetTransfer.class, transfer).post(body).build();
        String destination = "/repos/owner/new/releases/42/assets";
        var next = UploadService.redirectedRequest(redirect(original, 307, destination));
        assertEquals("POST", next.method());
        assertSame(body, next.body());
        assertSame(transfer, next.tag(UploadService.AssetTransfer.class));
        transfer.started = true;
        assertThrows(IOException.class, () -> UploadService.redirectedRequest(redirect(next, 307, destination)));
    }

    @Test
    public void 发行上传地址来自任务目标且令牌只附加到GitHub() throws IOException {
        var endpoint = UploadService.releaseUploadUrl("test-owner", "test.repo", "42");
        assertEquals("https://uploads.github.com/repos/test-owner/test.repo/releases/42/assets", endpoint.toString());
        var upload = new Request.Builder().url(endpoint).build();
        var api = new Request.Builder().url("https://api.github.com/repos/test-owner/test.repo/releases/42").build();
        assertEquals("token test-token", UploadService.authorizedRequest(upload, "test-token").header("Authorization"));
        assertEquals("token test-token", UploadService.authorizedRequest(api, "test-token").header("Authorization"));
        assertNull(upload.header("Authorization"));
        assertTrue(UploadService.isReleaseHost(HttpUrl.get("https://api.github.com/repositories/1"), "api.github.com"));
        assertFalse(UploadService.isReleaseHost(endpoint, "api.github.com"));
        for (String nonGitHub : new String[]{"https://example.test/assets", "http://uploads.github.com/assets",
                "https://uploads.github.com.example.test/assets", "https://api.github.com:444/assets"}) {
            var invalid = new Request.Builder().url(nonGitHub).build();
            assertThrows(IOException.class, () -> UploadService.authorizedRequest(invalid, "test-token"));
        }
        assertThrows(IllegalArgumentException.class, () -> UploadService.releaseUploadUrl("test-owner", "..", "42"));
        assertThrows(IllegalArgumentException.class, () -> UploadService.releaseUploadUrl("test-owner", "repo", "42/other"));
    }

    @Test
    public void GitHub迁移重定向保留发布PATCH且拒绝改用GET或跨主机() throws IOException {
        var body = RequestBody.create("{\"draft\":false}", MediaType.get("application/json"));
        var original = new Request.Builder().url("https://api.github.com/repos/owner/old/releases/42")
                .patch(body).build();
        String target = "/repositories/123/releases/42";
        for (int code : new int[]{301, 302, 307, 308}) {
            var next = UploadService.redirectedRequest(redirect(original, code, target));
            assertEquals("PATCH", next.method());
            assertSame(body, next.body());
            assertEquals("https://api.github.com" + target, next.url().toString());
        }
        assertNull(UploadService.redirectedRequest(redirect(original, 303, target)));
        assertEquals("GET", UploadService.redirectedRequest(redirect(original.newBuilder().get().build(), 303, target)).method());
        assertThrows(IOException.class, () -> UploadService.redirectedRequest(
                redirect(original, 301, "https://uploads.github.com" + target)));
        assertThrows(IOException.class, () -> UploadService.redirectedRequest(
                redirect(original, 307, "http://api.github.com" + target)));
    }

    private static Response redirect(Request request, int code, String location) {
        return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code)
                .message("Moved").header("Location", location).build();
    }

    private static AuthUser account(String loginId, String token) {
        AuthUser user = new AuthUser(token);
        user.setLoginId(loginId);
        return user;
    }
}
