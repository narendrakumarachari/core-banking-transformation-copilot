package com.abc.icbtc.config;

import java.time.Clock;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.data.web.config.EnableSpringDataWebSupport.PageSerializationMode;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import java.util.concurrent.Executor;

/** Shared infrastructure beans. */
@Configuration
// @Async background jobs and caching.
// The async executor is a bounded pool so background work (knowledge
// reindexing) can never starve request threads; the cache is an
// in-memory ConcurrentMap cache — no new infrastructure.
@EnableAsync
@EnableCaching
// Audit (and other paged) endpoints serialise Spring Data Page as the stable
// PagedModel DTO instead of the raw PageImpl structure.
@EnableSpringDataWebSupport(pageSerializationMode = PageSerializationMode.VIA_DTO)
public class AppConfig {

    /** System clock, exposed as a bean so time-dependent code is testable. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    /** Bounded executor for @Async background jobs. */
    @Bean(name = "icbtcTaskExecutor")
    public Executor icbtcTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("icbtc-async-");
        executor.initialize();
        return executor;
    }

    /** In-memory cache. Only static-per-boot data is cached — see
     * {@code SystemController} — so no demo state can ever go stale. */
    @Bean
    public CacheManager cacheManager() {
        return new ConcurrentMapCacheManager("systemInfo");
    }
}
