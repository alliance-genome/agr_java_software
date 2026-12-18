package org.alliancegenome.api.service;

import static org.alliancegenome.api.response.JsonResultResponse.DISTINCT_FIELD_VALUES;
import static org.elasticsearch.index.query.QueryBuilders.boolQuery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.alliancegenome.api.es.query.Pagination;
import org.alliancegenome.api.response.JsonResultResponse;
import org.alliancegenome.core.document.SpeciesSummaryDocument;
import org.alliancegenome.core.es.util.IndexName;
import org.alliancegenome.curation_api.model.document.es.GeneExpressionDocument;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.index.query.TermQueryBuilder;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.sort.SortOrder;

import jakarta.enterprise.context.RequestScoped;

@RequestScoped
public class ExpressionESService extends ESService {

	public JsonResultResponse<GeneExpressionDocument> getExpressionAnnotations(List<String> geneIDs, String termID, String focusTaxonId, Pagination pagination) {
		return getExpressionAnnotations(geneIDs, termID, focusTaxonId, pagination, true);
	}

	JsonResultResponse<GeneExpressionDocument> getRibbonAnnotations(String geneID, Pagination pagination) {
		return getExpressionAnnotations(List.of(geneID), null, null, pagination, false);
	}

	private JsonResultResponse<GeneExpressionDocument> getExpressionAnnotations(List<String> geneIDs, String termID, String focusTaxonId, Pagination pagination, boolean includeFilterOptions) {
		BoolQueryBuilder boolQuery = boolQuery();
		boolQuery.filter(new TermQueryBuilder("category", "gene_expression_annotation"));

		if (termID != null) {
			BoolQueryBuilder termQuery = boolQuery();
			termQuery.should(QueryBuilders.termQuery("termIds.keyword", termID));
			boolQuery.must(termQuery);
		}

		if (CollectionUtils.isNotEmpty(geneIDs)) {
			boolQuery.must(QueryBuilders.termsQuery("geneExpressionAnnotation.expressionAnnotationSubject.primaryExternalId.keyword", geneIDs));
		}

		JsonResultResponse<GeneExpressionDocument> result = new JsonResultResponse<>();
		if (includeFilterOptions) {
			result.setSupplementalData(getSupplementalData(boolQuery));
		}

		addTableFilter(pagination, boolQuery);
		
		LinkedHashMap<String, SortOrder> sortOrders = getExpressionSortOrders(pagination, focusTaxonId);
		SearchResponse searchResponse = getSearchResponse(IndexName.SITE_INDEX, boolQuery, pagination, sortOrders, false);


		List<GeneExpressionDocument> list = new ArrayList<>();
		for (SearchHit searchHit : searchResponse.getHits().getHits()) {
			try {
				GeneExpressionDocument document = mapper.readValue(searchHit.getSourceAsString(), GeneExpressionDocument.class);
				list.add(document);
			} catch (Exception e) {
				e.printStackTrace();
			}
		}

		result.setResults(list);
		result.setTotal((int) searchResponse.getHits().getTotalHits().value);

		return result;
	}
	
	private LinkedHashMap<String, SortOrder> getExpressionSortOrders(Pagination pagination, String focusTaxonId) {
		
		LinkedHashMap<String, SortOrder> sortingMap = new LinkedHashMap<>();
		LinkedHashMap<String, String> sortingSetMap = new LinkedHashMap<>();

		sortingSetMap.put("species", "geneExpressionAnnotation.expressionAnnotationSubject.taxon.species.fullName.keyword");
		sortingSetMap.put("gene", "geneExpressionAnnotation.expressionAnnotationSubject.geneSymbol.displayText.sort");
		sortingSetMap.put("location", "geneExpressionAnnotation.whereExpressedStatement.sort");
		sortingSetMap.put("stage", "geneExpressionAnnotation.whenExpressedStageName.sort");
		sortingSetMap.put("assay", "geneExpressionAnnotation.expressionAssayUsed.name.sort");
		String defaultSort = "geneExpressionAnnotation.expressionAnnotationSubject.geneSymbol.displayText.sort";
		if (StringUtils.isNotEmpty(focusTaxonId)) {
			SpeciesSummaryDocument species = speciesESDAO.byTaxonID(focusTaxonId);
			if (species != null) {
				defaultSort = "speciesOrder." + species.getTaxonIDPart();
			}
		}
		sortingSetMap.put("default", defaultSort);

		String sortField = pagination.getSortBy() != null ? pagination.getSortBy() : "default";

		switch (sortField) {
			case "default" :
				sortingMap.put(sortingSetMap.get("default"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("location"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("stage"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("assay"), SortOrder.ASC);
				break;
			case "species" :
				sortingMap.put(sortingSetMap.get("species"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("default"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("gene"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("location"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("stage"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("assay"), SortOrder.ASC);
				break;
			case "location" :
				sortingMap.put(sortingSetMap.get("location"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("stage"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("assay"), SortOrder.ASC);
				break;
			case "assay" :
				sortingMap.put(sortingSetMap.get("assay"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("location"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("stage"), SortOrder.ASC);
				break;
			case "stage" :
				sortingMap.put(sortingSetMap.get("stage"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("location"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("assay"), SortOrder.ASC);
				break;
			case "gene" :
				sortingMap.put(sortingSetMap.get("gene"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("location"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("stage"), SortOrder.ASC);
				sortingMap.put(sortingSetMap.get("assay"), SortOrder.ASC);
				break;
		}
		
		return sortingMap;
	}
	
	private Map<String, Object> getSupplementalData(BoolQueryBuilder unfilteredQuery) {

		Map<String, String> aggregationFields = new HashMap<>();
		aggregationFields.put("geneExpressionAnnotation.expressionAnnotationSubject.taxon.species.fullName.keyword", "species");
		aggregationFields.put("geneExpressionAnnotation.whereExpressedStatement.keyword", "location");
		aggregationFields.put("geneExpressionAnnotation.whenExpressedStageName.keyword", "stage");
		aggregationFields.put("geneExpressionAnnotation.expressionAssayUsed.name.keyword", "assay");

		Map<String, List<String>> distinctFieldValueMap = getAggregations(IndexName.SITE_INDEX, unfilteredQuery, aggregationFields, null, false, false);
		Map<String, Object> supplementalData = new LinkedHashMap<>();
		supplementalData.put(DISTINCT_FIELD_VALUES, distinctFieldValueMap);
		return supplementalData;
	}
}
