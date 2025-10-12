package com.dat.backend.authservice.listener;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ProducerListener implements IProducerListener<String, Object> {

    @Override
    public void onSuccess(String key, Object value, long duration) {
        log.info("Successfully sent message with key: {} in {} ms", key, duration);
        log.info("Send value: {}", value);
    }

    @Override
    public void onError(String key, Object value, Exception exception) {
        log.error("Error in ProducerListener: {}", exception.getMessage());
        // TODO: implement retry logic or fallback mechanism
    }
}
