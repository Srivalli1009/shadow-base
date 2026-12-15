package com.shadowbase.service;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class CdcTrafficConsumer {

    private static final Logger log = LoggerFactory.getLogger(CdcTrafficConsumer.class);

    private final TrafficReplayService trafficReplayService;
    private final ActionLogService actionLogService;

    public CdcTrafficConsumer(TrafficReplayService trafficReplayService, ActionLogService actionLogService) {
        this.trafficReplayService = trafficReplayService;
        this.actionLogService = actionLogService;
    }

    @KafkaListener(
            id = DebeziumConnectorService.LISTENER_ID,
            topicPattern = "${shadowbase.kafka.topic-pattern:shadowbase\\.public\\..*}",
            groupId = "${shadowbase.kafka.group-id:shadowbase-replay-consumer}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onDebeziumEvent(ConsumerRecord<String, String> record) {
        String payload = record.value();
        if (payload == null || payload.isBlank()) {
            return; // Ignore tombstone messages
        }
        log.debug("Consumed Debezium CDC event from topic={} partition={} offset={}",
                record.topic(), record.partition(), record.offset());
        var replayed = trafficReplayService.replayDebeziumEvent(payload, record.topic(), "LIVE_KAFKA", null);
        actionLogService.log(
                "KAFKA_CDC_CONSUME",
                "Traffic Replay",
                replayed.getTableName(),
                replayed.getReplayStatus().name(),
                "Java Kafka consumer read topic '" + record.topic() + "' and replayed "
                        + replayed.getOperation() + " into Shadow DB."
        );
    }
}
