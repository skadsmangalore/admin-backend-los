package com.los.documentStorage;

public interface DocumentStorageService {

	StoredObject upload(String objectName, byte[] content, String contentType);

	StoredContent download(String objectName, String version);

	void delete(String objectName, String version);

	record StoredObject(String objectName, String version) {
	}

	record StoredContent(byte[] content, String contentType) {
	}
}
