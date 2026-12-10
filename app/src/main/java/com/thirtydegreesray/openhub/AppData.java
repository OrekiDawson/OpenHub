

package com.thirtydegreesray.openhub;

import androidx.annotation.Nullable;

import com.thirtydegreesray.openhub.util.state.AutoAccess;
import com.thirtydegreesray.openhub.dao.AuthUser;
import com.thirtydegreesray.openhub.mvp.model.User;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Created on 2017/7/14.
 *
 * @author ThirtyDegreesRay
 */

public enum  AppData {
    INSTANCE;

    @AutoAccess(dataName = "appData_loggedUser") User loggedUser;
    @AutoAccess(dataName = "appData_authUser") volatile AuthUser authUser;
    @AutoAccess(dataName = "appData_systemDefaultLocal") Locale systemDefaultLocal;
    private String authSessionId = UUID.randomUUID().toString();

    public record AuthSession(@Nullable AuthUser account, String id) {}

    public User getLoggedUser() {
        return loggedUser;
    }

    public void setLoggedUser(User loggedUser) {
        this.loggedUser = loggedUser;
    }

    public AuthUser getAuthUser() {
        return authUser;
    }

    public synchronized void setAuthUser(AuthUser authUser) {
        if (!sameCredentials(this.authUser, authUser)) authSessionId = UUID.randomUUID().toString();
        this.authUser = authUser;
    }

    /** A user-initiated sign-in replaces the session even if the credential is unchanged. */
    public synchronized void startAuthSession(AuthUser account) {
        authSessionId = UUID.randomUUID().toString();
        authUser = account;
    }

    public synchronized AuthSession getAuthSession() {
        return new AuthSession(authUser, authSessionId);
    }

    public synchronized void replaceRefreshedAuthUser(AuthSession expected, AuthUser updated) {
        if (authUser != null && authSessionId.equals(expected.id()) && sameCredentials(authUser, expected.account())
                && Objects.equals(updated.getLoginId(), authUser.getLoginId())) {
            authUser = updated;
        }
    }

    private static boolean sameCredentials(@Nullable AuthUser first, @Nullable AuthUser second) {
        return first == second || (first != null && second != null
                && Objects.equals(first.getLoginId(), second.getLoginId())
                && Objects.equals(first.getAccessToken(), second.getAccessToken()));
    }

    @Nullable public String getAccessToken() {
        AuthUser selected = authUser;
        return selected == null ? null : selected.getAccessToken();
    }

    public Locale getSystemDefaultLocal() {
        if(systemDefaultLocal == null){
            systemDefaultLocal = Locale.getDefault();
        }
        return systemDefaultLocal;
    }

}
