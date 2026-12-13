package org.alliancegenome.api.service;

import static org.elasticsearch.index.query.QueryBuilders.termQuery;
import static org.junit.Assert.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.alliancegenome.api.es.dao.SearchDAO;
import org.alliancegenome.api.es.search.Category;
import org.alliancegenome.api.es.search.RelatedDataLink;
import org.alliancegenome.core.es.util.IndexName;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilder;
import org.junit.Test;

public class SearchServiceTest {

	@Test
	public void geneWithoutRelatedDataCountsAllelesInSearchResultIndex() {
		String nameKey = "Tp53 (Rno)";
		SearchService service = new SearchService(new SearchDAO() {
			@Override
			public Long performCountQuery(IndexName indexName, QueryBuilder query) {
				assertEquals(IndexName.SEARCH_RESULT, indexName);
				List<QueryBuilder> filters = ((BoolQueryBuilder) query).filter();
				return filters.contains(termQuery("category", Category.ALLELE.getName())) && filters.contains(termQuery("genes.keyword", nameKey)) ? 4L : 0L;
			}
		});
		Map<String, Object> gene = new HashMap<>();
		gene.put("category", Category.GENE.getName());
		gene.put("nameKey", nameKey);

		service.addRelatedDataLinks(gene);

		List<?> links = (List<?>) gene.get("relatedData");
		assertEquals(1, links.size());
		RelatedDataLink allele = (RelatedDataLink) links.get(0);
		assertEquals(Category.ALLELE.getName(), allele.getCategory());
		assertEquals(Long.valueOf(4), allele.getCount());
	}
}
