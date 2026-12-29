package org.alliancegenome.indexer.indexers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.alliancegenome.core.config.RestConfig;
import org.alliancegenome.core.document.TransgenicAlleleConstruct;
import org.alliancegenome.core.document.TransgenicAlleleSummaryDocument;
import org.alliancegenome.curation_api.model.document.es.TransgenicAlleleDocument;
import org.alliancegenome.curation_api.model.entities.Construct;
import org.alliancegenome.curation_api.model.entities.Gene;
import org.junit.Test;

/** SCRUM-6759: components come from the cassettes in the curation API's transgenic allele document. */
public class TransgenicAlleleIndexerTest {

	private static final String TOOL = """
		{"relation": {"name": "expresses"}, "cassetteTransgenicToolAssociationObject": {"type": "TransgenicTool",
			"primaryExternalId": "FB:FBto0000039", "transgenicToolSymbol": {"formatText": "lacZ", "displayText": "lacZ"}}}""";

	private static String gene(String relation, String id, String symbol) {
		return """
			{"relation": {"name": "%s"}, "cassetteGenomicEntityAssociationObject": {"type": "Gene",
				"primaryExternalId": "%s", "geneSymbol": {"formatText": "%s", "displayText": "%s"}}}""".formatted(relation, id, symbol, symbol);
	}

	private static String cassette(String relation, String lists) {
		return """
			{"relation": {"name": "%s"}, "constructCassetteAssociationObject": {"type": "Cassette", %s}}""".formatted(relation, lists);
	}

	private static Construct construct(String fields, String... cassettes) throws Exception {
		String json = """
			{"type": "TransgenicAlleleDocument", "constructList": [{"type": "Construct", %s, "constructCassetteAssociations": [%s]}]}"""
			.formatted(fields, String.join(",", cassettes));
		return RestConfig.createObjectMapper().readValue(json, TransgenicAlleleDocument.class).getConstructList().getFirst();
	}

	private static List<String> symbols(List<Gene> components) {
		return components.stream().map(component -> component.getGeneSymbol().getDisplayText()).toList();
	}

	@Test
	public void readsEveryKindOfComponentFromTheCassettes() throws Exception {
		TransgenicAlleleConstruct result = TransgenicAlleleIndexer.buildConstruct(construct("\"primaryExternalId\": \"FB:FBtp1\"",
			cassette("has_transcriptional_unit", "\"cassetteGenomicEntityAssociations\": [" + gene("is_regulated_by", "FB:FBgn1", "Hsp26") + "," + gene("targets", "FB:FBgn2", "p53")
				+ "," + gene("expresses", "FB:FBgn3", "hh") + "], \"cassetteTransgenicToolAssociations\": [" + TOOL + "]"),
			cassette("has_component", """
				"cassetteStrAssociations": [{"relation": {"name": "expresses"}, "cassetteStrAssociationObject": {"type": "SequenceTargetingReagent", "primaryExternalId": "FB:FBsf1", "name": "sgRNA-1"}}],
				"cassetteComponents": [{"relation": {"name": "is_regulated_by"}, "componentSymbol": "PTET"}]""")));

		assertEquals(List.of("hh", "lacZ", "sgRNA-1"), symbols(result.getExpressedGenes()));
		assertEquals(List.of("Hsp26", "PTET"), symbols(result.getRegulatoryGenes()));
		assertEquals(List.of("p53"), symbols(result.getTargetedGenes()));
		// only genes carry an ID: the pages link every component with an ID to a gene page
		assertEquals("FB:FBgn3", result.getExpressedGenes().get(0).getPrimaryExternalId());
		assertNull(result.getExpressedGenes().get(1).getPrimaryExternalId());
		assertNull(result.getExpressedGenes().get(2).getPrimaryExternalId());
		assertNull(result.getConstruct().getConstructCassetteAssociations());
	}

	@Test
	public void leavesOutSelectableMarkers() throws Exception {
		TransgenicAlleleConstruct result = TransgenicAlleleIndexer.buildConstruct(construct("\"primaryExternalId\": \"FB:FBtp1\"",
			cassette("has_selectable_marker", "\"cassetteGenomicEntityAssociations\": [" + gene("expresses", "FB:FBgn0003996", "w") + "," + gene("is_regulated_by", "FB:FBgn0003996", "w") + "]")));

		assertTrue(result.getExpressedGenes().isEmpty());
		assertTrue(result.getRegulatoryGenes().isEmpty());
	}

	@Test
	public void listsAComponentOfSeveralCassettesOnce() throws Exception {
		String lists = "\"cassetteGenomicEntityAssociations\": [" + gene("expresses", "FB:FBgn3", "hh") + "], \"cassetteTransgenicToolAssociations\": [" + TOOL + "]";
		TransgenicAlleleConstruct result = TransgenicAlleleIndexer.buildConstruct(construct("\"primaryExternalId\": \"FB:FBtp1\"",
			cassette("has_transcriptional_unit", lists), cassette("has_transcriptional_unit", lists)));

		assertEquals(List.of("hh", "lacZ"), symbols(result.getExpressedGenes()));
	}

	private static void assertStopsOnComponentWithoutSymbol(String componentId, String lists) throws Exception {
		Construct construct = construct("\"primaryExternalId\": \"FB:FBtp1\"", cassette("has_transcriptional_unit", lists));

		IllegalStateException exception = assertThrows(IllegalStateException.class, () -> TransgenicAlleleIndexer.buildConstruct(construct));
		assertEquals("Component " + componentId + " of construct FB:FBtp1 has no symbol", exception.getMessage());
	}

	@Test
	public void stopsOnAComponentWithoutASymbol() throws Exception {
		assertStopsOnComponentWithoutSymbol("FB:FBgn9", """
			"cassetteGenomicEntityAssociations": [{"relation": {"name": "expresses"}, "cassetteGenomicEntityAssociationObject": {"type": "Gene", "primaryExternalId": "FB:FBgn9"}}]""");
		assertStopsOnComponentWithoutSymbol("FB:FBto9", """
			"cassetteTransgenicToolAssociations": [{"relation": {"name": "expresses"}, "cassetteTransgenicToolAssociationObject": {"type": "TransgenicTool", "primaryExternalId": "FB:FBto9"}}]""");
		assertStopsOnComponentWithoutSymbol("FB:FBsf9", """
			"cassetteStrAssociations": [{"relation": {"name": "expresses"}, "cassetteStrAssociationObject": {"type": "SequenceTargetingReagent", "primaryExternalId": "FB:FBsf9"}}]""");
		assertStopsOnComponentWithoutSymbol("(free text)", """
			"cassetteComponents": [{"relation": {"name": "expresses"}}]""");
	}

	@Test
	public void placeholderConstructWithoutCassettesUsesItsModInternalId() throws Exception {
		TransgenicAlleleConstruct result = TransgenicAlleleIndexer.buildConstruct(construct("\"modInternalId\": \"MGI:3772691_con\", \"placeholder\": true"));

		assertEquals("MGI:3772691_con", result.getConstruct().getPrimaryExternalId());
		assertTrue(result.getExpressedGenes().isEmpty());
	}

	private static TransgenicAlleleDocument entry(Boolean hasDisease, Boolean hasPhenotype) {
		TransgenicAlleleDocument entry = new TransgenicAlleleDocument();
		entry.setHasDiseaseAnnotations(hasDisease);
		entry.setHasPhenotypeAnnotations(hasPhenotype);
		return entry;
	}

	@Test
	public void keepsAnnotationFlagsWhenALaterConstructHasNone() {
		TransgenicAlleleSummaryDocument document = new TransgenicAlleleSummaryDocument();
		TransgenicAlleleIndexer.mergeAnnotationFlags(document, entry(true, false));
		TransgenicAlleleIndexer.mergeAnnotationFlags(document, entry(null, null));

		assertEquals(true, document.getHasDiseaseAnnotations());
		assertEquals(false, document.getHasPhenotypeAnnotations());

		TransgenicAlleleIndexer.mergeAnnotationFlags(document, entry(false, true));
		assertEquals(true, document.getHasDiseaseAnnotations());
		assertEquals(true, document.getHasPhenotypeAnnotations());
	}

	@Test
	public void annotationFlagsNoEntryHasStayNull() {
		TransgenicAlleleSummaryDocument document = new TransgenicAlleleSummaryDocument();
		TransgenicAlleleIndexer.mergeAnnotationFlags(document, entry(null, null));
		TransgenicAlleleIndexer.mergeAnnotationFlags(document, entry(null, null));

		assertNull(document.getHasDiseaseAnnotations());
		assertNull(document.getHasPhenotypeAnnotations());
	}
}
