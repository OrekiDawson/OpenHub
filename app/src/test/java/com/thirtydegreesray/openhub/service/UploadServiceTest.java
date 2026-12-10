package com.thirtydegreesray.openhub.service;

import com.thirtydegreesray.openhub.AppData;
import com.thirtydegreesray.openhub.dao.AuthUser;
import org.junit.Test;
import okhttp3.HttpUrl;
import okhttp3.Request;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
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
            app.setAuthUser(account("second", "second-token"));
            app.setAuthUser(first);
            assertNotEquals(original.id(), app.getAuthSession().id());
            app.replaceRefreshedAuthUser(original, account("first", "obsolete-refresh"));
            assertEquals("old-token", app.getAccessToken());
        } finally {
            app.setAuthUser(previous);
        }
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

    private static AuthUser account(String loginId, String token) {
        AuthUser user = new AuthUser(token);
        user.setLoginId(loginId);
        return user;
    }
}
