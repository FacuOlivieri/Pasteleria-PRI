package com.pasteleriaPri.Pasteleria.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.scheduling.annotation.AsyncConfigurer;

import java.util.concurrent.Executor;

/** Runs @Async methods on the caller thread, so a test can assert right after the request. Use with @Import. */
@TestConfiguration
public class SyncAsyncConfig implements AsyncConfigurer {

    @Override
    public Executor getAsyncExecutor() {
        return new SyncTaskExecutor();
    }
}
