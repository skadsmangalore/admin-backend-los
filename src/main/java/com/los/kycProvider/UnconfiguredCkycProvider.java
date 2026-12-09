package com.los.kycProvider;

import com.los.kycException.KycProviderUnavailableException;

public class UnconfiguredCkycProvider implements CkycProvider {
	@Override
	public SearchResult search(SearchCommand command) {
		throw new KycProviderUnavailableException("CKYC");
	}

	@Override
	public DownloadResult download(DownloadCommand command) {
		throw new KycProviderUnavailableException("CKYC");
	}

	@Override
	public UploadResult upload(UploadCommand command) {
		throw new KycProviderUnavailableException("CKYC");
	}
}
