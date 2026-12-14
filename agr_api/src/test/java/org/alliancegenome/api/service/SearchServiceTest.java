package org.alliancegenome.api.service;

import static org.elasticsearch.index.query.QueryBuilders.termQuery;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.alliancegenome.api.es.dao.SearchDAO;
import org.alliancegenome.api.es.search.Category;
import org.alliancegenome.api.es.search.RelatedDataLink;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilder;
import org.junit.Test;

public class SearchServiceTest {

	@Test
	public void geneWithoutRelatedDataCountsMatchingAlleles() {
		String nameKey = "Tp53 (Rno)";
		SearchService service = new SearchService(new SearchDAO() {
			@Override
			public List<Long> performCountQueries(List<QueryBuilder> queries) {
				return queries.stream().map(this::count).toList();
			}

			private Long count(QueryBuilder query) {
				List<QueryBuilder> filters = ((BoolQueryBuilder) query).filter();
				return filters.contains(termQuery("category", Category.ALLELE.getName())) && filters.contains(termQuery("genes.keyword", nameKey)) ? 4L : 0L;
			}
		});
		Map<String, Object> gene = new HashMap<>();
		gene.put("category", Category.GENE.getName());
		gene.put("nameKey", nameKey);

		service.addRelatedDataLinks(gene);

		List<RelatedDataLink> links = links(gene);
		assertEquals(1, links.size());
		RelatedDataLink allele = links.getFirst();
		assertEquals(Category.ALLELE.getName(), allele.getCategory());
		assertEquals(Long.valueOf(4), allele.getCount());
	}

	@Test
	public void mixedPageCountsDistinctQueriesTogetherAndPreservesLinkOrder() {
		SearchService service = new SearchService(new SearchDAO() {
			@Override
			public List<Long> performCountQueries(List<QueryBuilder> queries) {
				assertEquals(7, queries.size());
				return List.of(3L, 0L, 0L, 0L, 9L, 6L, 2L);
			}
		});
		Map<String, Object> gene = new HashMap<>(Map.of("category", Category.GENE.getName(), "nameKey", "gene"));
		Map<String, Object> duplicate = new HashMap<>(gene);
		Map<String, Object> go = new HashMap<>(Map.of("category", Category.GO.getName(), "nameKey", "term", "branch", "cellular_component"));
		Map<String, Object> stored = Map.of("category", Category.GENE.getName(), "nameKey", "stored", "relatedData", List.of());

		service.addRelatedDataLinks(List.of(gene, stored, go, duplicate));

		assertEquals(List.of(Category.DISEASE.getName(), Category.MODEL.getName()), links(gene).stream().map(RelatedDataLink::getCategory).toList());
		assertEquals(List.of(3L, 9L), links(gene).stream().map(RelatedDataLink::getCount).toList());
		assertEquals(links(gene), links(duplicate));
		assertNotSame(links(gene).getFirst(), links(duplicate).getFirst());
		assertEquals(List.of("Genes Annotated with this GO Term", "Genes Expressed in this Structure"), links(go).stream().map(RelatedDataLink::getLabel).toList());
		assertEquals(List.of(6L, 2L), links(go).stream().map(RelatedDataLink::getCount).toList());
		assertEquals(List.of(), links(stored));
	}

	@Test
	public void countFailurePreservesResultsAndStoredLinks() {
		SearchService service = new SearchService(new SearchDAO() {
			@Override
			public List<Long> performCountQueries(List<QueryBuilder> queries) throws IOException {
				throw new IOException("Count search timed out");
			}
		});
		Map<String, Object> gene = new HashMap<>(Map.of("category", Category.GENE.getName(), "nameKey", "gene"));
		List<?> existing = List.of(Map.of("count", 4));
		Map<String, Object> stored = Map.of("category", Category.GENE.getName(), "nameKey", "stored", "relatedData", existing);

		service.addRelatedDataLinks(List.of(gene, stored));

		assertEquals("gene", gene.get("nameKey"));
		assertEquals(List.of(), links(gene));
		assertSame(existing, stored.get("relatedData"));
	}

	@SuppressWarnings("unchecked")
	private static List<RelatedDataLink> links(Map<String, Object> result) {
		return (List<RelatedDataLink>) result.get("relatedData");
	}
}
