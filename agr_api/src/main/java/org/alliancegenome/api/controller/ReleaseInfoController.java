package org.alliancegenome.api.controller;

import org.alliancegenome.core.document.ReleaseInfoDocument;
import org.alliancegenome.api.rest.interfaces.ReleaseInfoRESTInterface;
import org.alliancegenome.api.service.ReleaseInfoService;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

@RequestScoped
public class ReleaseInfoController implements ReleaseInfoRESTInterface {

	@Inject ReleaseInfoService releaseService;

	@Override
	public Response getReleaseInfo() {
		ReleaseInfoDocument releaseInfo = releaseService.getReleaseInfo();
		if (releaseInfo == null) {
			return Response.noContent().build();
		}
		// SCRUM-6427: releaseInfo only changes once per release, so let CloudFront and browsers cache successful responses
		return Response.ok(releaseInfo).header(HttpHeaders.CACHE_CONTROL, "public, max-age=300").build();
	}

}
