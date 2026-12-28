package org.matheclipse.io.system;

import org.junit.jupiter.api.Test;

/**
 * The biomolecular functions as the servlets and the consoles see them, with all modules
 * initialized by {@link org.matheclipse.io.IOInit#init()}. The modules must not replace each other's
 * functions.
 */
public class BioAvailabilityTest extends AbstractTestCase {

  @Test
  public void testSimilarityIsTheScore() {
    check("NeedlemanWunschSimilarity(\"KLMNOP\", \"KLMxNOP\")", //
        "5.0");
    check("NeedlemanWunschSimilarity(\"MKWA\", \"MRWA\", SimilarityRules -> \"PAM250\")", //
        "28.0");
  }

  @Test
  public void testProteinDataOfSequenceAndEntity() {
    check("ProteinData(BioSequence(\"Peptide\", \"MKWA\"), \"Length\")", //
        "4");
    check("ProteinData(\"PFN1\", \"Name\")", //
        "Profilin-1");
  }
}
