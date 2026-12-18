package org.alliancegenome.api.es.dao;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import org.alliancegenome.core.es.util.EsClientFactory;
import org.alliancegenome.core.es.util.IndexName;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.index.query.QueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.aggregations.AggregationBuilder;
import org.elasticsearch.search.aggregations.AggregationBuilders;
import org.elasticsearch.search.aggregations.bucket.filter.Filters;
import org.elasticsearch.search.aggregations.bucket.filter.FiltersAggregator.KeyedFilter;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightBuilder;
import org.elasticsearch.search.rescore.QueryRescorerBuilder;
import org.elasticsearch.search.sort.FieldSortBuilder;
import org.elasticsearch.search.sort.SortOrder;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class SearchDAO extends ESDAO {

	private static final int COUNT_QUERY_BATCH_SIZE = 50;
	private static final String RELATED_COUNTS_AGGREGATION = "related_counts";

	/** Exact counts in input order, with one bounded search in flight at a time. */
	public List<Long> performCountQueries(List<QueryBuilder> queries) throws IOException {
		List<Long> counts = new ArrayList<>(queries.size());
		for (int start = 0; start < queries.size(); start += COUNT_QUERY_BATCH_SIZE) {
			List<QueryBuilder> batch = queries.subList(start, Math.min(start + COUNT_QUERY_BATCH_SIZE, queries.size()));
			SearchRequest request = new SearchRequest(IndexName.SEARCH_RESULT.getIndexName());
			request.allowPartialSearchResults(false);
			request.source(buildCountSearchSource(batch));
			SearchResponse response = executeCountSearch(request);
			if (response.isTimedOut() || response.getFailedShards() > 0 || Boolean.TRUE.equals(response.isTerminatedEarly()) || response.getAggregations() == null) {
				throw new IOException("Incomplete related-data count response");
			}
			Filters filters = response.getAggregations().get(RELATED_COUNTS_AGGREGATION);
			if (filters == null) {
				throw new IOException("Missing related-data count aggregation");
			}
			for (int index = 0; index < batch.size(); index++) {
				Filters.Bucket bucket = filters.getBucketByKey(Integer.toString(index));
				if (bucket == null) {
					throw new IOException("Missing related-data count bucket");
				}
				counts.add(bucket.getDocCount());
			}
		}
		return counts;
	}

	private SearchSourceBuilder buildCountSearchSource(List<QueryBuilder> queries) {
		KeyedFilter[] filters = new KeyedFilter[queries.size()];
		for (int index = 0; index < queries.size(); index++) {
			filters[index] = new KeyedFilter(Integer.toString(index), queries.get(index));
		}
		// Each keyed filter already contains the full count predicate. A document
		// can contribute to multiple buckets, but only once per bucket.
		return new SearchSourceBuilder().size(0).trackTotalHits(false)
			.query(QueryBuilders.matchAllQuery())
			.aggregation(AggregationBuilders.filters(RELATED_COUNTS_AGGREGATION, filters));
	}

	protected SearchResponse executeCountSearch(SearchRequest request) throws IOException {
		return EsClientFactory.getDefaultEsClient().search(request, RequestOptions.DEFAULT);
	}

	public Long performCountQuery(IndexName indexName, QueryBuilder query) {
		SearchSourceBuilder searchSourceBuilder = new SearchSourceBuilder();

		searchSourceBuilder.query(query);
		searchSourceBuilder.size(0);
		searchSourceBuilder.trackTotalHits(true);

		SearchRequest searchRequest = new SearchRequest(indexName.getIndexName());
		searchRequest.source(searchSourceBuilder);

		SearchResponse response = null;

		try {
			response = EsClientFactory.getDefaultEsClient().search(searchRequest, RequestOptions.DEFAULT);
		} catch (IOException e) {
			e.printStackTrace();
		}

		if (response != null && response.getHits() != null) {
			return response.getHits().getTotalHits().value;
		} else {
			return 0L;
		}

	}

	public SearchResponse performQuery(IndexName indexName, QueryBuilder query, List<AggregationBuilder> aggBuilders, QueryRescorerBuilder rescorerBuilder, List<String> responseFields, int limit, int offset, HighlightBuilder highlighter, LinkedHashMap<String, SortOrder> sorts, Boolean debug) {
		return performQuery(indexName, query, aggBuilders, rescorerBuilder, responseFields, limit, offset, highlighter, sorts, null, debug);
	}

	public SearchResponse performQuery(IndexName indexName, QueryBuilder query, List<AggregationBuilder> aggBuilders, QueryRescorerBuilder rescorerBuilder, List<String> responseFields, int limit, int offset, HighlightBuilder highlighter, LinkedHashMap<String, SortOrder> sorts, Map<String, Boolean> fieldSorter,
		Boolean debug) {
		return performQuery(indexName, query, aggBuilders, rescorerBuilder, responseFields, limit, offset, highlighter, sorts, fieldSorter, null, debug);
	}

	public SearchResponse performQuery(IndexName indexName, QueryBuilder query, List<AggregationBuilder> aggBuilders, QueryRescorerBuilder rescorerBuilder, List<String> responseFields, int limit, int offset, HighlightBuilder highlighter, LinkedHashMap<String, SortOrder> sorts, Map<String, Boolean> fieldSorter,
		List<String> sourceExcludes, Boolean debug) {
		return performQuery(List.of(indexName), query, aggBuilders, rescorerBuilder, responseFields, limit, offset, highlighter, sorts, fieldSorter, sourceExcludes, debug);
	}

	public SearchResponse performQuery(List<IndexName> indexNames, QueryBuilder query, List<AggregationBuilder> aggBuilders, QueryRescorerBuilder rescorerBuilder, List<String> responseFields, int limit, int offset, HighlightBuilder highlighter, LinkedHashMap<String, SortOrder> sorts, Map<String, Boolean> fieldSorter,
		List<String> sourceExcludes, Boolean debug) {

		SearchSourceBuilder searchSourceBuilder = new SearchSourceBuilder();

		String[] excludes = (sourceExcludes == null || sourceExcludes.isEmpty()) ? null : sourceExcludes.toArray(new String[0]);
		searchSourceBuilder.fetchSource(responseFields.toArray(new String[responseFields.size()]), excludes);

		if (debug != null && debug) {
			searchSourceBuilder.explain(true);
		}

		if (rescorerBuilder != null) {
			searchSourceBuilder.addRescorer(rescorerBuilder);
		}

		searchSourceBuilder.query(query);
		searchSourceBuilder.size(limit);
		searchSourceBuilder.from(offset);
		searchSourceBuilder.trackTotalHits(true);

		if (fieldSorter != null) {
			fieldSorter.forEach((key, value) -> {
				FieldSortBuilder fieldSortBuilder = new FieldSortBuilder(key);
				fieldSortBuilder.missing(value ? "_last" : "_first");
				searchSourceBuilder.sort(fieldSortBuilder);
			});
		}

		if (sorts != null) {
			for (Entry<String, SortOrder> entry : sorts.entrySet()) {
				searchSourceBuilder.sort(entry.getKey(), entry.getValue());
			}
		}

		searchSourceBuilder.highlighter(highlighter);

		for (AggregationBuilder aggBuilder : aggBuilders) {
			searchSourceBuilder.aggregation(aggBuilder);
		}

		if (debug != null && debug) {
			log.info("searchSourceBuilder: " + searchSourceBuilder);
		} else {
			log.debug("searchSourceBuilder: " + searchSourceBuilder);
		}

		SearchRequest searchRequest = new SearchRequest(indexNames.stream().map(IndexName::getIndexName).toArray(String[]::new));
		searchRequest.source(searchSourceBuilder);

		if (debug != null && debug) {
			log.info("Request: " + searchRequest);
		} else {
			log.debug("Request: " + searchRequest);
		}

		SearchResponse response = null;

		try {
			response = EsClientFactory.getDefaultEsClient().search(searchRequest, EsClientFactory.LARGE_RESPONSE_REQUEST_OPTIONS);
		} catch (IOException e) {
			e.printStackTrace();
		}

		return response;
	}

}