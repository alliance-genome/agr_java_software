package org.alliancegenome.api.service;

import static org.junit.Assert.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.alliancegenome.api.dto.RibbonEntity;
import org.alliancegenome.api.dto.RibbonSection;
import org.alliancegenome.api.dto.RibbonSummary;
import org.alliancegenome.api.es.query.Pagination;
import org.alliancegenome.api.response.JsonResultResponse;
import org.alliancegenome.core.es.util.IndexName;
import org.apache.lucene.search.TotalHits;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.action.search.SearchResponseSections;
import org.elasticsearch.action.search.ShardSearchFailure;
import org.elasticsearch.common.bytes.BytesArray;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.SearchHits;
import org.elasticsearch.search.sort.SortOrder;
import org.junit.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

public class ExpressionRibbonESServiceTest {

	@Test
	public void onlyTheTableRequestsFilterOptions() {
		CapturingExpressionService service = new CapturingExpressionService();
		service.mapper = new ObjectMapper();
		ExpressionRibbonESService ribbon = new ExpressionRibbonESService() {
			@Override
			public Map<String, Object> getGene(String geneID) {
				throw new AssertionError("Expected the annotation to supply the gene");
			}

			@Override
			public RibbonSummary getRibbonSections() {
				RibbonSummary summary = new RibbonSummary();
				summary.setDiseaseRibbonSections(List.of(new RibbonSection(), new RibbonSection(), new RibbonSection()));
				return summary;
			}
		};
		ribbon.expressionService = service;
		List<String> genes = List.of("MGI:1");

		RibbonEntity entity = ribbon.getExpressionRibbonSummary(genes).getDiseaseRibbonEntities().get(0);
		assertEquals("Example", entity.getLabel());
		assertEquals(1, entity.getNumberOfAnnotations());
		assertEquals(1, service.searches);
		assertEquals(0, service.aggregations);

		var table = service.getExpressionAnnotations(genes, null, null, new Pagination(1, 10, null, null));
		assertEquals(2, service.searches);
		assertEquals(1, service.aggregations);
		assertEquals(Map.of("location", List.of("heart")), table.getSupplementalData().get(JsonResultResponse.DISTINCT_FIELD_VALUES));
	}

	private static class CapturingExpressionService extends ExpressionESService {
		private int searches;
		private int aggregations;

		@Override
		protected Map<String, List<String>> getAggregations(IndexName indexName, BoolQueryBuilder query, Map<String, String> fields,
			String focusTaxonId, boolean useSpeciesAggregation, boolean debug) {
			aggregations++;
			assertEquals(Set.of("species", "location", "stage", "assay"), Set.copyOf(fields.values()));
			return Map.of("location", List.of("heart"));
		}

		@Override
		protected SearchResponse getSearchResponse(IndexName indexName, BoolQueryBuilder query, Pagination pagination,
			LinkedHashMap<String, SortOrder> sorts, boolean debug) {
			searches++;
			SearchHit hit = new SearchHit(1, "hit-1", null, Map.of(), Map.of());
			hit.sourceRef(new BytesArray("""
				{"geneExpressionAnnotation":{
					"dataProvider":{"type":"Organization","abbreviation":"MGI"},
					"expressionAnnotationSubject":{"type":"Gene","geneSymbol":{"displayText":"Example"},
						"taxon":{"type":"NCBITaxonTerm","curie":"NCBITaxon:10090","species":{"fullName":"Mus musculus"}}},
					"whereExpressedStatement":"heart","expressionPattern":{"type":"ExpressionPattern","whenExpressed":{"type":"TemporalContext"}}
				}}
				"""));
			SearchHits hits = new SearchHits(new SearchHit[] { hit }, new TotalHits(1, TotalHits.Relation.EQUAL_TO), 1.0f);
			SearchResponseSections sections = new SearchResponseSections(hits, null, null, false, null, null, 1);
			return new SearchResponse(sections, null, 1, 1, 0, 1L, ShardSearchFailure.EMPTY_ARRAY, SearchResponse.Clusters.EMPTY);
		}
	}
}
