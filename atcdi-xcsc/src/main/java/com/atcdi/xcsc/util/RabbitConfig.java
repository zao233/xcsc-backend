package com.atcdi.xcsc.util;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;

import java.util.Collections;

@Configuration
public class RabbitConfig {

    @Value(value = "${spring.rabbitmq.queue.file-process}")
    private String FILE_PROCESS_QUEUE;
    /**
     * 声明文件处理队列
     */
    @Bean
    public Queue fileProcessQueue() {
        // durable=true：队列持久化
        return new Queue(FILE_PROCESS_QUEUE, true);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}