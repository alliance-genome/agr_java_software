package org.alliancegenome.indexer.indexers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingDeque;

import org.alliancegenome.core.config.ConfigHelper;
import org.alliancegenome.core.config.RestConfig;
import org.alliancegenome.core.document.GeneTransgenicAlleleSummaryDocument;
import org.alliancegenome.core.document.TransgenicAlleleConstruct;
import org.alliancegenome.core.document.TransgenicAlleleSummaryDocument;
import org.alliancegenome.core.es.util.ProcessDisplayHelper;
import org.alliancegenome.curation_api.interfaces.document.AlleleDocumentInterface;
import org.alliancegenome.curation_api.model.document.es.TransgenicAlleleDocument;
import org.alliancegenome.curation_api.model.entities.Allele;
import org.alliancegenome.curation_api.model.entities.Cassette;
import org.alliancegenome.curation_api.model.entities.Construct;
import org.alliancegenome.curation_api.model.entities.Gene;
import org.alliancegenome.curation_api.model.entities.SequenceTargetingReagent;
import org.alliancegenome.curation_api.model.entities.Species;
import org.alliancegenome.curation_api.model.entities.TransgenicTool;
import org.alliancegenome.curation_api.model.entities.VocabularyTerm;
import org.alliancegenome.curation_api.model.entities.associations.CassetteGenomicEntityAssociation;
import org.alliancegenome.curation_api.model.entities.associations.CassetteStrAssociation;
import org.alliancegenome.curation_api.model.entities.associations.CassetteTransgenicToolAssociation;
import org.alliancegenome.curation_api.model.entities.associations.ConstructCassetteAssociation;
import org.alliancegenome.curation_api.model.entities.slotAnnotations.CassetteComponentSlotAnnotation;
import org.alliancegenome.curation_api.model.entities.slotAnnotations.GeneSymbolSlotAnnotation;
import org.alliancegenome.curation_api.model.entities.slotAnnotations.TransgenicToolSymbolSlotAnnotation;
import org.alliancegenome.curation_api.response.SearchResponse;
import org.alliancegenome.indexer.config.IndexerConfig;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;

import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;
import si.mazi.rescu.RestProxyFactory;

@Slf4j
public class TransgenicAlleleIndexer extends Indexer {

	private static final String SELECTABLE_MARKER_RELATION = "has_selectable_marker";

	private final AlleleDocumentInterface alleleApi = RestProxyFactory.createProxy(AlleleDocumentInterface.class, ConfigHelper.getCurationApiUrl(), RestConfig.config);

	private final HashMap<String, Object> params = new HashMap<>() {{
		put("internal", false);
		put("obsolete", false);
	}};

	public TransgenicAlleleIndexer(IndexerConfig config) {
		super(config);

	}

	@Override
	protected void index(ProcessDisplayHelper display) {
		List<TransgenicAlleleSummaryDocument> alleleList = indexTransgenicAlleleSummary();
		display.startProcess(alleleList.size());
		indexTransgenicAlleleAnnotations(alleleList);
	}

	private void indexTransgenicAlleleAnnotations(List<TransgenicAlleleSummaryDocument> documents) {
		Map<Gene, Set<GeneTransgenicAlleleSummaryDocument>> geneMap = new LinkedHashMap<>();
		documents.forEach(transgenicAlleleSummaryDocument -> {
			// obtain affected genes per document
			transgenicAlleleSummaryDocument.getTransgenicAlleleConstructs().forEach(transgenicAlleleConstruct -> {
				if (CollectionUtils.isNotEmpty(transgenicAlleleConstruct.getExpressedGenes())) {
					addGenesToMap(transgenicAlleleConstruct.getExpressedGenes(), geneMap, transgenicAlleleSummaryDocument);
				}
				if (CollectionUtils.isNotEmpty(transgenicAlleleConstruct.getRegulatoryGenes())) {
					addGenesToMap(transgenicAlleleConstruct.getRegulatoryGenes(), geneMap, transgenicAlleleSummaryDocument);
				}
				if (CollectionUtils.isNotEmpty(transgenicAlleleConstruct.getTargetedGenes())) {
					addGenesToMap(transgenicAlleleConstruct.getTargetedGenes(), geneMap, transgenicAlleleSummaryDocument);
				}
			});
		});
		List<GeneTransgenicAlleleSummaryDocument> lists = geneMap.values().stream().flatMap(Collection::stream).toList();
		indexDocuments(indexerConfig.getDefaultIndexName(), lists);
	}

	private void addGenesToMap(List<Gene> genes, Map<Gene, Set<GeneTransgenicAlleleSummaryDocument>> geneMap, TransgenicAlleleSummaryDocument transgenicAlleleSummaryDocument) {
		// components without an ID (transgenic tools, STRs, free text) have no gene page
		genes.stream().filter(gene -> gene.getPrimaryExternalId() != null).forEach(gene -> {
			Set<GeneTransgenicAlleleSummaryDocument> geneList = geneMap.computeIfAbsent(gene, k -> new HashSet<>());
			GeneTransgenicAlleleSummaryDocument document = new GeneTransgenicAlleleSummaryDocument(gene);
			document.setAlleleDocument(transgenicAlleleSummaryDocument);
			geneList.add(document);
		});

	}

	private List<TransgenicAlleleSummaryDocument> indexTransgenicAlleleSummary() {
		SearchResponse<TransgenicAlleleDocument> searchResponse = alleleApi.findDocuments(0, 0, params);
		ProcessDisplayHelper display = new ProcessDisplayHelper();
		display.startProcess("Pulling Transgenic Alleles from curation", searchResponse.getTotalResults());
		Map<Allele, TransgenicAlleleSummaryDocument> documentMap = new LinkedHashMap<>();
		int batchSize = indexerConfig.getBufferSize();
		int maxPage = (int) (searchResponse.getTotalResults() / batchSize);
		for (int page = 0; page <= maxPage; page++) {
			SearchResponse<TransgenicAlleleDocument> response = alleleApi.findDocuments(page, batchSize, params);
			for (TransgenicAlleleDocument da : response.getResults()) {
				if (da == null) {
					continue;
				}
				Species species = da.getAllele().getTaxon().getSpecies();
				if (species == null) {
					continue;
				}
				TransgenicAlleleSummaryDocument document = documentMap.computeIfAbsent(da.getAllele(), allele -> {
					stripInternalOrObsoleteNotes(allele.getRelatedNotes());
					TransgenicAlleleSummaryDocument doc = new TransgenicAlleleSummaryDocument();
					doc.setAllele(allele);
					doc.setPhylogeneticSortingIndex(allele.getTaxon().getSpecies().getPhylogeneticOrder());
					return doc;
				});
				List<TransgenicAlleleConstruct> constructList = document.getTransgenicAlleleConstructs();
				if (constructList == null) {
					constructList = new ArrayList<>();
					document.setTransgenicAlleleConstructs(constructList);
				}
				for (Construct construct : CollectionUtils.emptyIfNull(da.getConstructList())) {
					constructList.add(buildConstruct(construct));
				}
				mergeAnnotationFlags(document, da);
				document.setPhylogeneticSortingIndex(da.getAllele().getTaxon().getSpecies().getPhylogeneticOrder());
			}
			display.progressProcess(response.getReturnedRecords());
		}
		display.finishProcess();
		Collection<TransgenicAlleleSummaryDocument> values = documentMap.values();
		indexDocuments(indexerConfig.getDefaultIndexName(), new ArrayList<>(new HashSet<>(values)));
		return new ArrayList<>(values);
	}

	/**
	 * An allele has annotations when any of its entries says so: curation can send one entry per construct. It leaves
	 * the flags out for constructs without genes, so a flag that no entry has stays null: not known, rather than false.
	 */
	static void mergeAnnotationFlags(TransgenicAlleleSummaryDocument document, TransgenicAlleleDocument entry) {
		document.setHasDiseaseAnnotations(mergeFlag(document.getHasDiseaseAnnotations(), entry.getHasDiseaseAnnotations()));
		document.setHasPhenotypeAnnotations(mergeFlag(document.getHasPhenotypeAnnotations(), entry.getHasPhenotypeAnnotations()));
	}

	private static Boolean mergeFlag(Boolean current, Boolean added) {
		if (current == null) {
			return added;
		}
		return current || Boolean.TRUE.equals(added);
	}

	/**
	 * Groups the components of the construct's cassettes by their relation. The cassettes are then removed from the
	 * construct, so they are not stored in every document that holds it.
	 */
	static TransgenicAlleleConstruct buildConstruct(Construct construct) {
		// MGI special handling
		if (Boolean.TRUE.equals(construct.getPlaceholder()) && ObjectUtils.isEmpty(construct.getPrimaryExternalId()) && construct.getModInternalId() != null) {
			construct.setPrimaryExternalId(construct.getModInternalId());
		}
		TransgenicAlleleConstruct transgenicAlleleConstruct = new TransgenicAlleleConstruct();
		transgenicAlleleConstruct.setConstruct(construct);
		transgenicAlleleConstruct.setExpressedGenes(getComponents(construct, "expresses"));
		transgenicAlleleConstruct.setRegulatoryGenes(getComponents(construct, "is_regulated_by"));
		transgenicAlleleConstruct.setTargetedGenes(getComponents(construct, "targets"));
		construct.setConstructCassetteAssociations(null);
		return transgenicAlleleConstruct;
	}

	/**
	 * The construct's components with the given relation, each listed once even when several cassettes have it.
	 * Selectable markers (such as w[+mC]) are left out: they say nothing about what the construct is for, and would
	 * list many FlyBase insertions on the white gene page only for their marker.
	 */
	private static List<Gene> getComponents(Construct construct, String relationName) {
		Map<String, Gene> components = new LinkedHashMap<>();
		for (ConstructCassetteAssociation cassetteAssociation : CollectionUtils.emptyIfNull(construct.getConstructCassetteAssociations())) {
			Cassette cassette = cassetteAssociation.getConstructCassetteAssociationObject();
			if (cassette == null || hasRelation(cassetteAssociation.getRelation(), SELECTABLE_MARKER_RELATION)) {
				continue;
			}
			for (CassetteGenomicEntityAssociation association : CollectionUtils.emptyIfNull(cassette.getCassetteGenomicEntityAssociations())) {
				if (hasRelation(association.getRelation(), relationName) && association.getCassetteGenomicEntityAssociationObject() instanceof Gene gene) {
					addComponent(components, gene, gene.getPrimaryExternalId(), construct);
				}
			}
			for (CassetteTransgenicToolAssociation association : CollectionUtils.emptyIfNull(cassette.getCassetteTransgenicToolAssociations())) {
				if (hasRelation(association.getRelation(), relationName)) {
					TransgenicTool tool = association.getCassetteTransgenicToolAssociationObject();
					TransgenicToolSymbolSlotAnnotation symbol = tool.getTransgenicToolSymbol();
					Gene component = symbol == null ? new Gene() : getNonGeneComponent(symbol.getDisplayText(), symbol.getFormatText());
					addComponent(components, component, tool.getPrimaryExternalId(), construct);
				}
			}
			for (CassetteStrAssociation association : CollectionUtils.emptyIfNull(cassette.getCassetteStrAssociations())) {
				if (hasRelation(association.getRelation(), relationName)) {
					SequenceTargetingReagent reagent = association.getCassetteStrAssociationObject();
					addComponent(components, getNonGeneComponent(reagent.getName(), reagent.getName()), reagent.getPrimaryExternalId(), construct);
				}
			}
			for (CassetteComponentSlotAnnotation component : CollectionUtils.emptyIfNull(cassette.getCassetteComponents())) {
				if (hasRelation(component.getRelation(), relationName)) {
					addComponent(components, getNonGeneComponent(component.getComponentSymbol(), component.getComponentSymbol()), "(free text)", construct);
				}
			}
		}
		return new ArrayList<>(components.values());
	}

	private static boolean hasRelation(VocabularyTerm relation, String relationName) {
		return relation != null && relationName.equals(relation.getName());
	}

	/** Stops the indexer on a component without a symbol: leaving it out would finish the run with data missing. */
	private static void addComponent(Map<String, Gene> components, Gene component, String componentId, Construct construct) {
		if (component.getGeneSymbol() == null || component.getGeneSymbol().getFormatText() == null) {
			String constructId = ObjectUtils.firstNonNull(construct.getPrimaryExternalId(), construct.getModInternalId());
			throw new IllegalStateException("Component " + componentId + " of construct " + constructId + " has no symbol");
		}
		String key = component.getPrimaryExternalId() != null ? component.getPrimaryExternalId() : "symbol:" + component.getGeneSymbol().getFormatText();
		components.putIfAbsent(key, component);
	}

	/** A component that is not a gene, held as a gene without an ID so that the pages show its symbol without a link. */
	private static Gene getNonGeneComponent(String displayText, String formatText) {
		GeneSymbolSlotAnnotation symbol = new GeneSymbolSlotAnnotation();
		symbol.setDisplayText(displayText);
		symbol.setFormatText(formatText);
		Gene component = new Gene();
		component.setGeneSymbol(symbol);
		return component;
	}

	@Override
	protected void startSingleThread(LinkedBlockingDeque<String> queue) {
	}

	@Override
	protected ObjectMapper customizeObjectMapper(ObjectMapper objectMapper) {
		return RestConfig.config.getJacksonObjectMapperFactory().createObjectMapper();
	}
}
