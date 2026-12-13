package io.github.cansuukorkmmaz.shopsense.config;

import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String RECOMMENDER_EXECUTOR = "recommenderExecutor";

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    /**
     * Bounded pool for forwarding interactions to the engine. When the queue is full (engine very
     * slow) new events are dropped with a warning rather than blocking user requests; they remain
     * in the database.
     */
    @Bean(name = RECOMMENDER_EXECUTOR)
    ThreadPoolTaskExecutor recommenderExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("recommender-sync-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(1_000);
        executor.setRejectedExecutionHandler((task, pool) ->
                log.warn("Recommender sync queue is full - dropping one interaction event"));
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        return executor;
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
