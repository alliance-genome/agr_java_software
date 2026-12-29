package org.alliancegenome.core.document;

import java.util.List;

import org.alliancegenome.curation_api.model.entities.Construct;
import org.alliancegenome.curation_api.model.entities.Gene;
import org.alliancegenome.curation_api.view.CurationView;

import com.fasterxml.jackson.annotation.JsonView;

import lombok.Data;

/**
 * A construct of a transgenic allele with its components, grouped by their relation to the construct's cassettes.
 * Components that are not genes (transgenic tools, STRs, free text) are held as genes that only have a symbol.
 */
@Data
@JsonView(CurationView.TransgenicAllelesDocument.class)
public class TransgenicAlleleConstruct {

	private Construct construct;
	private List<Gene> expressedGenes;
	private List<Gene> targetedGenes;
	private List<Gene> regulatoryGenes;
}
