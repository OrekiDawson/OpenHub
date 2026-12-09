package com.thirtydegreesray.openhub.mvp.presenter;

import com.thirtydegreesray.openhub.http.core.HttpObserver;
import com.thirtydegreesray.openhub.http.core.HttpResponse;
import com.thirtydegreesray.openhub.mvp.contract.IIssueDetailContract;
import com.thirtydegreesray.openhub.mvp.model.Issue;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import retrofit2.Response;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

public class IssueDetailPresenterTest {
    @Test
    public void 初始化请求返回时保留已经编辑的正文() {
        List<Issue> displayed = new ArrayList<>();
        IssueDetailPresenter presenter = new IssueDetailPresenter(null) {
            @Override
            @SuppressWarnings("unchecked")
            protected <T> void generalRxHttpExecute(IObservableCreator<T> creator,
                                                   HttpObserver<T> observer,
                                                   boolean readCacheFirst) {
                responses.add((HttpObserver<Issue>) observer);
            }
        };
        IIssueDetailContract.View view = (IIssueDetailContract.View) Proxy.newProxyInstance(
                IIssueDetailContract.View.class.getClassLoader(),
                new Class<?>[]{IIssueDetailContract.View.class}, (proxy, method, args) -> {
                    if (method.getName().equals("showIssue")) displayed.add((Issue) args[0]);
                    return null;
                });
        presenter.attachView(view);
        Issue legacy = new Issue();
        legacy.setRepoUrl("https://api.github.com/repos/owner/repo");
        legacy.setNumber(1);
        legacy.setBodyHtml("<p>Old text</p>");
        presenter.issue = legacy;
        presenter.onViewInitialized();
        assertEquals(List.of(legacy), displayed);
        assertEquals(1, responses.size());

        Issue edited = new Issue();
        edited.setBody("New text");
        presenter.setIssue(edited);
        responses.getFirst().onSuccess(new HttpResponse<>(Response.success(legacy)));
        assertSame(edited, presenter.getIssue());
        assertEquals(List.of(legacy), displayed);
    }

    private final List<HttpObserver<Issue>> responses = new ArrayList<>();
}
