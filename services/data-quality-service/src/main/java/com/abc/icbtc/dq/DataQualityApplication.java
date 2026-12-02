package com.abc.icbtc.dq;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * ICBTC data-quality microservice (gap C: data migration intelligence).
 * Owns a synthetic legacy staging dataset with planted defects, and provides
 * profiling, a dry-run migration with count/sum reconciliation, a legacy vs
 * modern dual-run comparison and field lineage. Results are published to Kafka
 * so the notification service can alert data engineers.
 */
@SpringBootApplication
public class DataQualityApplication {

    public static void main(String[] args) {
        SpringApplication.run(DataQualityApplication.class, args);
    }
}
