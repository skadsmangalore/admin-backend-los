package com.los.documentStorage;

import com.google.cloud.storage.Blob;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import com.los.customerException.DocumentStorageException;
import com.los.customerException.DocumentStorageUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class GcsDocumentStorageService implements DocumentStorageService {

	private static final Logger log = LoggerFactory.getLogger(GcsDocumentStorageService.class);

	private final ObjectProvider<Storage> storageProvider;
	private final boolean enabled;
	private final String bucket;

	public GcsDocumentStorageService(
			ObjectProvider<Storage> storageProvider,
			@Value("${gcp.storage.enabled:false}") boolean enabled,
			@Value("${gcp.storage.bucket:}") String bucket) {
		this.storageProvider = storageProvider;
		this.enabled = enabled;
		this.bucket = bucket == null ? "" : bucket.trim();
	}

	@Override
	public StoredObject upload(String objectName, byte[] content, String contentType) {
		Storage storage = requireStorage();
		try {
			BlobInfo blobInfo = BlobInfo.newBuilder(BlobId.of(bucket, objectName))
					.setContentType(contentType)
					.build();
			Blob blob = storage.create(blobInfo, content, Storage.BlobTargetOption.doesNotExist());
			return new StoredObject(blob.getName(), Long.toString(blob.getGeneration()));
		} catch (StorageException exception) {
			log.error("GCS upload failed: bucket={}, code={}, reason={}",
					bucket, exception.getCode(), exception.getReason(), exception);
			throw new DocumentStorageException("The customer document could not be uploaded", exception);
		}
	}

	@Override
	public StoredContent download(String objectName, String version) {
		Storage storage = requireStorage();
		try {
			Blob blob = storage.get(blobId(objectName, version));
			if (blob == null || !blob.exists()) {
				throw new DocumentStorageException("The stored customer document is unavailable");
			}
			String contentType = blob.getContentType() == null
					? "application/octet-stream"
					: blob.getContentType();
			return new StoredContent(blob.getContent(), contentType);
		} catch (StorageException exception) {
			log.error("GCS download failed: code={}, reason={}",
					exception.getCode(), exception.getReason(), exception);
			throw new DocumentStorageException("The customer document could not be downloaded", exception);
		}
	}

	@Override
	public void delete(String objectName, String version) {
		Storage storage = requireStorage();
		try {
			storage.delete(blobId(objectName, version));
		} catch (StorageException exception) {
			log.error("GCS delete failed: code={}, reason={}",
					exception.getCode(), exception.getReason(), exception);
			throw new DocumentStorageException("The customer document could not be deleted", exception);
		}
	}

	private Storage requireStorage() {
		if (!enabled) {
			throw new DocumentStorageUnavailableException();
		}
		if (bucket.isBlank()) {
			throw new DocumentStorageUnavailableException("GCS_BUCKET_NAME is not configured");
		}
		Storage storage = storageProvider.getIfAvailable();
		if (storage == null) {
			throw new DocumentStorageUnavailableException();
		}
		return storage;
	}

	private BlobId blobId(String objectName, String version) {
		if (version == null || version.isBlank()) {
			return BlobId.of(bucket, objectName);
		}
		try {
			return BlobId.of(bucket, objectName, Long.parseLong(version));
		} catch (NumberFormatException exception) {
			throw new DocumentStorageException("The stored document version is invalid");
		}
	}
}
