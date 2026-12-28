package org.matheclipse.bio.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Pairwise alignment and similarity of biomolecular sequences, and the substitution matrices which
 * this module supplies. The result of a similarity function is the score of the alignment.
 */
public class BioAlignmentFunctionsTest extends AbstractTestCase {

  @Test
  public void testScoresAreNotMatchCounts() {
    // the scores of plain strings stay those of the core module
    check("NeedlemanWunschSimilarity(\"KLMNOP\", \"KLMxNOP\")", //
        "5.0");
    check("NeedlemanWunschSimilarity(\"KLM\", \"klm\")", //
        "-3.0");
    check("SmithWatermanSimilarity({1, 2, 3, 4}, {1, 3, 4})", //
        "2.0");
    check("NeedlemanWunschSimilarity(\"\", \"klm\")", //
        "3.0");
    check("Options(NeedlemanWunschSimilarity)", //
        "{GapPenalty->0,IgnoreCase->False,SimilarityRules->Automatic}");
  }

  @Test
  public void testBioSequenceArguments() {
    check("NeedlemanWunschSimilarity(BioSequence(\"Peptide\", \"MKWA\"), "
        + "BioSequence(\"Peptide\", \"MRWA\"))", //
        "2.0");
    check("SmithWatermanSimilarity(BioSequence(\"DNA\", \"TTACG\"), \"ACG\")", //
        "3.0");
    // the parts are strings
    check("SequenceAlignment(BioSequence(\"DNA\", \"ACGTT\"), BioSequence(\"DNA\", \"AGTT\"))", //
        "{A,{C,},GTT}");
  }

  @Test
  public void testGapsAndCaseInMatrix() {
    // the score of the letters is 20, and each of the two letters left out costs 4
    check("NeedlemanWunschSimilarity(\"MWAKL\", \"WAK\", SimilarityRules -> \"BLOSUM62\")", //
        "12.0");
    check("SmithWatermanSimilarity(\"MWAKL\", \"WAK\", SimilarityRules -> \"BLOSUM62\")", //
        "20.0");
    // a matrix has no scores for letters in lower case
    check("NeedlemanWunschSimilarity(\"mwa\", \"MYA\", SimilarityRules -> \"BLOSUM62\")", //
        "-3.0");
    check("NeedlemanWunschSimilarity(\"mwa\", \"MYA\", SimilarityRules -> \"BLOSUM62\", "
        + "IgnoreCase -> True)", //
        "11.0");
  }

  @Test
  public void testLetterCounts() {
    check("LetterCounts(BioSequence(\"DNA\", \"GATTA\"))", //
        "<|T->2,A->2,G->1|>");
  }

  @Test
  @Tag("slow")
  public void testNamedMatrix() {
    // M/M 6, K/R 3, W/W 17, A/A 2
    check("NeedlemanWunschSimilarity(\"MKWA\", \"MRWA\", SimilarityRules -> \"PAM250\")", //
        "28.0");
    // a match is 5; the spelling of the name doesn't matter and U is read as T
    check("NeedlemanWunschSimilarity(\"ACGT\", \"ACGT\", SimilarityRules -> \"NUC.4.4\")", //
        "20.0");
    check("NeedlemanWunschSimilarity(\"ACGU\", \"ACGT\", SimilarityRules -> \"nuc44\")", //
        "20.0");
    check("NeedlemanWunschSimilarity(\"klm\", \"klm\", SimilarityRules -> \"NOSUCHMATRIX\")", //
        "NeedlemanWunschSimilarity(klm,klm,SimilarityRules->NOSUCHMATRIX)");
  }

  @Test
  public void testStopLetterInMatrix() {
    // the stop of a sequence is "." and that of the matrix is "*": M/M 5, W/W 11, stop/stop 1
    check("NeedlemanWunschSimilarity(BioSequence(\"Peptide\", \"MW.\"), \"MW*\", "
        + "SimilarityRules -> \"BLOSUM62\")", //
        "17.0");
  }

  @Test
  public void testDistancesOfSequences() {
    check("HammingDistance(BioSequence(\"DNA\", \"ACGT\"), BioSequence(\"DNA\", \"AGGA\"))", //
        "2");
    check("EditDistance(BioSequence(\"DNA\", \"ACGT\"), BioSequence(\"DNA\", \"AGGTT\"))", //
        "2");
    check("DamerauLevenshteinDistance(BioSequence(\"RNA\", \"ACGU\"), \"CAGU\")", //
        "1");
    check("LongestCommonSubsequence(BioSequence(\"DNA\", \"ACGTAA\"), "
        + "BioSequence(\"DNA\", \"TCGTAC\"))", //
        "BioSequence[Type: DNA, Content: CGTA (4 letters)]");
    check("LongestCommonSequencePositions(BioSequence(\"DNA\", \"ACGTAA\"), "
        + "BioSequence(\"DNA\", \"TCGTAC\"))", //
        "{{{2,5}},{{2,5}}}");
  }
}
