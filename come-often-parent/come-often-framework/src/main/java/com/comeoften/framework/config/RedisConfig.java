package com.comeoften.framework.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scripting.support.ResourceScriptSource;

/**
 * Redis 脚本注册，禁止在 Java 里手拼 Lua 命令。
 */
@Configuration
public class RedisConfig {

    @Bean
    public DefaultRedisScript<Long> stockDeductScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/stock_deduct.lua")));
        script.setResultType(Long.class);
        return script;
    }

    /**
     * 任务锁释放脚本：比对 token 后再删除，GET 与 DEL 之间不会插进别人的 SETNX。
     */
    @Bean
    public DefaultRedisScript<Long> jobLockReleaseScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/job_lock_release.lua")));
        script.setResultType(Long.class);
        return script;
    }

    /**
     * 敏感词库版本广播容器。监听器由业务模块实现，这里只负责订阅，避免框架反向依赖业务包。
     */
    @Bean
    public RedisMessageListenerContainer sensitiveWordVersionContainer(RedisConnectionFactory connectionFactory,
                                                                       MessageListener sensitiveWordVersionListener,
                                                                       SensitiveWordProperties properties) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(sensitiveWordVersionListener, new ChannelTopic(properties.getVersionChannel()));
        return container;
    }
}
