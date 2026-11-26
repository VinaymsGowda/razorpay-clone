package com.vinayms.razorpayclone.messaging.autoconfigure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vinayms.razorpayclone.messaging.config.KafkaTopicProperties;
import com.vinayms.razorpayclone.messaging.config.MessagingProperties;
import com.vinayms.razorpayclone.messaging.dlq.DlqAdminController;
import com.vinayms.razorpayclone.messaging.dlq.DlqConsumerRecoverer;
import com.vinayms.razorpayclone.messaging.dlq.DlqPoller;
import com.vinayms.razorpayclone.messaging.dlq.DlqProcessor;
import com.vinayms.razorpayclone.messaging.dlq.DlqRepository;
import com.vinayms.razorpayclone.messaging.dlq.DlqService;
import com.vinayms.razorpayclone.messaging.outbox.OutboxCleanupJob;
import com.vinayms.razorpayclone.messaging.outbox.OutboxPoller;
import com.vinayms.razorpayclone.messaging.outbox.OutboxProcessor;
import com.vinayms.razorpayclone.messaging.outbox.OutboxRepository;
import com.vinayms.razorpayclone.messaging.outbox.OutboxService;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.ExponentialBackOff;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Gives every service its own {@code outbox} and {@code dlq_event} tables (in the service's own DB),
 * the pollers that publish them to Kafka, and a Kafka error handler that dead-letters poison records
 * into {@code dlq_event}.
 * <p>
 * {@link AutoConfigurationPackage} registers this package so the starter's JPA entities and
 * repositories are found next to the service's own. It must run before the JPA auto-configurations
 * for that to take effect.
 */
@AutoConfiguration(beforeName = {
        "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration",
        "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration"
})
@AutoConfigurationPackage(basePackages = "com.vinayms.razorpayclone.messaging")
@EnableScheduling
@EnableConfigurationProperties({KafkaTopicProperties.class, MessagingProperties.class})
@Import({OutboxPoller.class, OutboxProcessor.class, OutboxCleanupJob.class})
public class MessagingAutoConfiguration {

    @Bean
    public InitializingBean messagingPropertiesDefaults(MessagingProperties properties, Environment environment) {
        return () -> {
            if (properties.getRetryTopic() == null || properties.getRetryTopic().isBlank()) {
                String app = environment.getProperty("spring.application.name", "application");
                properties.setRetryTopic(app + ".retry");
            }
        };
    }

    @Bean
    public OutboxService outboxService(OutboxRepository outboxRepository, KafkaTopicProperties topicProperties,
                                       ObjectMapper objectMapper) {
        return new OutboxService(outboxRepository, topicProperties, objectMapper);
    }

    @Bean
    public DlqService dlqService(DlqRepository dlqRepository) {
        return new DlqService(dlqRepository);
    }

    @Bean
    public DlqProcessor dlqProcessor(DlqRepository dlqRepository, KafkaTemplate<String, String> kafkaTemplate,
                                     MessagingProperties properties) {
        return new DlqProcessor(dlqRepository, kafkaTemplate, properties);
    }

    @Bean
    public DlqPoller dlqPoller(DlqProcessor dlqProcessor) {
        return new DlqPoller(dlqProcessor);
    }

    /**
     * Retries a failing listener in memory with exponential backoff, then hands the record to
     * {@link DlqConsumerRecoverer}. Spring Boot applies this to the default listener container factory.
     */
    @Bean
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    public DefaultErrorHandler dlqErrorHandler(DlqService dlqService, MessagingProperties properties) {
        ExponentialBackOff backOff = new ExponentialBackOff(properties.getConsumerInitialBackoffMs(), 2.0);
        backOff.setMaxAttempts(properties.getConsumerRetries());
        DefaultErrorHandler handler = new DefaultErrorHandler(new DlqConsumerRecoverer(dlqService), backOff);
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }

    /** Declares this service's topics, their {@code .dlq} parking topics and the service retry topic. */
    @Bean
    public KafkaAdmin.NewTopics messagingTopics(KafkaTopicProperties topics, MessagingProperties messaging,
                                               Environment environment) {
        Set<String> names = new LinkedHashSet<>();
        for (String topic : topics.configuredTopics()) {
            names.add(topic);
            names.add(messaging.parkedTopicFor(topic));
        }
        String retryTopic = messaging.getRetryTopic();
        if (retryTopic == null || retryTopic.isBlank()) {
            retryTopic = environment.getProperty("spring.application.name", "application") + ".retry";
        }
        names.add(retryTopic);
        NewTopic[] newTopics = names.stream()
                .map(name -> TopicBuilder.name(name)
                        .partitions(topics.getPartitions())
                        .replicas(topics.getReplicas())
                        .build())
                .toArray(NewTopic[]::new);
        return new KafkaAdmin.NewTopics(newTopics);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @Import(DlqAdminController.class)
    static class DlqWebConfiguration {
    }
}
