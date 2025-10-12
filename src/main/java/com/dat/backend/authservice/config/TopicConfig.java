package com.dat.backend.authservice.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TopicConfig {

    @Bean
    public NewTopic authTopic() {
        return new NewTopic("auth-topic", 1, (short) 1);
    }

    @Bean
    public NewTopic registerTopic() {
        return new NewTopic("register-topic", 1, (short) 1);
    }
}
