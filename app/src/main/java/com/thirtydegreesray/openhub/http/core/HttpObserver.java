

package com.thirtydegreesray.openhub.http.core;

/**
 * Created by ThirtyDegreesRay on 2016/7/15 14:45
 */
public interface HttpObserver<T> {
    /**
     * Error
     * @param error
     */
    void onError(Throwable error);

    /**
     * success
     * @param response
     */
    void onSuccess(HttpResponse<T> response);

    /** 已返回缓存内容，随后还会收到回源结果或错误。 */
    default void onRefreshingCachedResult(HttpResponse<T> response) {
        onSuccess(response);
    }
}
