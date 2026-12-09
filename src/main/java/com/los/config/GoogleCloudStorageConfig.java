package com.los.config;

import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GoogleCloudStorageConfig {

	private static final Logger log = LoggerFactory.getLogger(GoogleCloudStorageConfig.class);

	@Bean
	@ConditionalOnProperty(name = "gcp.storage.enabled", havingValue = "true")
	public Storage googleCloudStorage(
			@Value("${gcp.storage.project-id}") String projectId) {
		if (projectId == null || projectId.isBlank()) {
			log.error(
					"GCP_PROJECT_ID is not set although customer document storage is enabled;"
							+ " document storage will be unavailable, other features are unaffected"
			);
			return null;
		}
		try {
			return StorageOptions.newBuilder()
					.setProjectId(projectId.trim())
					.build()
					.getService();
		} catch (RuntimeException exception) {
			log.error(
					"Failed to initialize Google Cloud Storage client;"
							+ " document storage will be unavailable, other features are unaffected",
					exception
			);
			return null;
		}
	}
}
