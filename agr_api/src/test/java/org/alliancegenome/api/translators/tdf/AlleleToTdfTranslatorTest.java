package org.alliancegenome.api.translators.tdf;

import static org.junit.Assert.assertEquals;

import java.util.List;

import org.alliancegenome.core.config.RestConfig;
import org.alliancegenome.core.document.GeneTransgenicAlleleSummaryDocument;
import org.junit.Test;

public class AlleleToTdfTranslatorTest {

	private static TransgenicAlleleDownloadRow row(String flags) throws Exception {
		String json = """
			{"alleleDocument": {%s
				"allele": {"type": "Allele", "primaryExternalId": "MGI:1", "alleleSymbol": {"formatText": "Tg1"}, "taxon": {"species": {"fullName": "Mus musculus"}}},
				"transgenicAlleleConstructs": [{"construct": {"type": "Construct", "primaryExternalId": "MGI:1_con", "constructSymbol": {"formatText": "Tg1 construct"}}}]}}""".formatted(flags);
		GeneTransgenicAlleleSummaryDocument document = RestConfig.createObjectMapper().readValue(json, GeneTransgenicAlleleSummaryDocument.class);
		return new AlleleToTdfTranslator().getTransgenicAlleleDownloadRowsForGenes(List.of(document)).getFirst();
	}

	@Test
	public void transgenicAlleleRowIsEmptyForMissingAnnotationFlags() throws Exception {
		TransgenicAlleleDownloadRow row = row("");

		assertEquals("MGI:1", row.getAlleleID());
		assertEquals("", row.getHasDisease());
		assertEquals("", row.getHasPhenotype());
	}

	@Test
	public void transgenicAlleleRowHasTheAnnotationFlags() throws Exception {
		TransgenicAlleleDownloadRow row = row("\"hasDiseaseAnnotations\": true, \"hasPhenotypeAnnotations\": false,");

		assertEquals("true", row.getHasDisease());
		assertEquals("false", row.getHasPhenotype());
	}
}
