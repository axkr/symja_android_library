package org.matheclipse.bio.system;

import org.junit.jupiter.api.Test;

/** Tier 1: construction and transformation of biomolecular sequences. */
public class BioSequenceFunctionsTest extends AbstractTestCase {

  @Test
  public void testBioSequenceTyped() {
    check("BioSequence(\"DNA\", \"ACGT\")", //
        "BioSequence[Type: DNA, Content: ACGT (4 letters)]");
    check("BioSequence(\"RNA\", \"ACGU\")", //
        "BioSequence[Type: RNA, Content: ACGU (4 letters)]");
    check("BioSequence(\"Peptide\", \"MSTA\")", //
        "BioSequence[Type: Peptide, Content: MSTA (4 letters)]");
  }

  @Test
  public void testBioSequenceInferred() {
    check("BioSequence(\"ACGT\")", //
        "BioSequence[Type: DNA, Content: ACGT (4 letters)]");
    check("BioSequence(\"ACGU\")", //
        "BioSequence[Type: RNA, Content: ACGU (4 letters)]");
  }

  @Test
  public void testBioSequenceUnknownType() {
    check("BioSequence(\"Protein\", \"MSTA\")", //
        "BioSequence(Protein,MSTA)");
  }

  @Test
  public void testBioSequenceQ() {
    check("BioSequenceQ(BioSequence(\"DNA\", \"ACGT\"))", //
        "True");
    check("BioSequenceQ(\"ACGT\")", //
        "False");
    check("BioSequenceQ(42)", //
        "False");
  }

  @Test
  public void testBioSequenceComplement() {
    check("BioSequenceComplement(BioSequence(\"DNA\", \"ACGT\"))", //
        "BioSequence[Type: DNA, Content: TGCA (4 letters)]");
    check("BioSequenceComplement(BioSequence(\"RNA\", \"ACGU\"))", //
        "BioSequence[Type: RNA, Content: UGCA (4 letters)]");
  }

  @Test
  public void testBioSequenceReverseComplement() {
    check("BioSequenceReverseComplement(BioSequence(\"DNA\", \"ACGT\"))", //
        "BioSequence[Type: DNA, Content: ACGT (4 letters)]");
    check("BioSequenceReverseComplement(BioSequence(\"DNA\", \"AAGT\"))", //
        "BioSequence[Type: DNA, Content: ACTT (4 letters)]");
  }

  @Test
  public void testBioSequenceTranscribe() {
    check("BioSequenceTranscribe(BioSequence(\"DNA\", \"ACGT\"))", //
        "BioSequence[Type: RNA, Content: ACGU (4 letters)]");
    // reverse transcription
    check("BioSequenceTranscribe(BioSequence(\"RNA\", \"ACGU\"))", //
        "BioSequence[Type: DNA, Content: ACGT (4 letters)]");
  }

  @Test
  public void testBioSequenceTranslate() {
    // ATG GCA -> Met Ala
    check("BioSequenceTranslate(BioSequence(\"DNA\", \"ATGGCA\"))", //
        "BioSequence[Type: Peptide, Content: MA (2 letters)]");
    check("BioSequenceTranslate(BioSequence(\"RNA\", \"AUGGCA\"))", //
        "BioSequence[Type: Peptide, Content: MA (2 letters)]");
  }

  @Test
  public void testBioSequenceTranslateTable() {
    // table 1 is the standard code, by number and by name
    check("BioSequenceTranslate(BioSequence(\"DNA\", \"ATGGCA\"), 1)", //
        "BioSequence[Type: Peptide, Content: MA (2 letters)]");
    // "Standard" is the NCBI name for the table BioJava ships as UNIVERSAL
    check("BioSequenceTranslate(BioSequence(\"DNA\", \"ATGGCA\"), \"Standard\")", //
        "BioSequence[Type: Peptide, Content: MA (2 letters)]");
    // BioJava's own spelling resolves too
    check("BioSequenceTranslate(BioSequence(\"DNA\", \"ATGGCA\"), \"VERTEBRATE_MITOCHONDRIAL\")", //
        "BioSequence[Type: Peptide, Content: MA (2 letters)]");
    // camel case resolves to the same table
    check("BioSequenceTranslate(BioSequence(\"DNA\", \"ATGGCA\"), \"VertebrateMitochondrial\")", //
        "BioSequence[Type: Peptide, Content: MA (2 letters)]");
  }

  @Test
  public void testBioSequenceInstances() {
    // R stands for A or G
    check("BioSequenceInstances(BioSequence(\"DNA\", \"AR\"))", //
        "{BioSequence[Type: DNA, Content: AA (2 letters)],BioSequence[Type: DNA, Content: AG (2 letters)]}");
    // an unambiguous sequence stands only for itself
    check("BioSequenceInstances(BioSequence(\"DNA\", \"AC\"))", //
        "{BioSequence[Type: DNA, Content: AC (2 letters)]}");
  }

  @Test
  public void testBioSequenceBackTranslateList() {
    // Met has exactly one codon, Trp has exactly one codon
    check("BioSequenceBackTranslateList(BioSequence(\"Peptide\", \"MW\"))", //
        "{BioSequence[Type: DNA, Content: ATGTGG (6 letters)]}");
  }

  @Test
  public void testBioSequenceBackTranslateListMaxItems() {
    // the six codons of Leu are CTN and TTR
    check("BioSequenceBackTranslateList(BioSequence(\"Peptide\", \"L\"))", //
        "{BioSequence[Type: DNA, Content: CTN (3 letters)],"
            + "BioSequence[Type: DNA, Content: TTR (3 letters)]}");
    check("Length(BioSequenceBackTranslateList(BioSequence(\"Peptide\", \"LL\")))", //
        "4");
    // the degenerate codons stand for all 36 back-translations
    check("Total(Length /@ BioSequenceInstances /@ BioSequenceBackTranslateList(\"LL\"))", //
        "36");
    // the option directly after the peptide, and after a translation table
    check("BioSequenceBackTranslateList(\"LL\", MaxItems -> 2)", //
        "{BioSequence[Type: DNA, Content: CTNCTN (6 letters)],"
            + "BioSequence[Type: DNA, Content: CTNTTR (6 letters)]}");
    check("Length(BioSequenceBackTranslateList(\"LL\", 1, MaxItems -> 3))", //
        "3");
    check("Length(BioSequenceBackTranslateList(StringRepeat(\"L\", 40), MaxItems -> 5))", //
        "5");
    check("BioSequenceBackTranslateList(\"LL\", MaxItems -> 0)", //
        "{}");
  }

  @Test
  public void testMaxItemsUnlimited() {
    check("BioSequenceInstances(BioSequence(\"DNA\", \"AR\"), MaxItems -> Infinity)", //
        "{BioSequence[Type: DNA, Content: AA (2 letters)],BioSequence[Type: DNA, Content: AG (2 letters)]}");
    check("BioSequenceInstances(BioSequence(\"DNA\", \"AR\"), MaxItems -> All)", //
        "{BioSequence[Type: DNA, Content: AA (2 letters)],BioSequence[Type: DNA, Content: AG (2 letters)]}");
    check("BioSequenceBackTranslateList(BioSequence(\"Peptide\", \"MW\"), MaxItems -> Infinity)", //
        "{BioSequence[Type: DNA, Content: ATGTGG (6 letters)]}");
  }

  @Test
  public void testInputFormRoundTrip() {
    check("InputForm(BioSequence(\"DNA\", \"ACGT\"))", //
        "BioSequence(\"DNA\",\"ACGT\",{})");
    check("BioSequence(\"DNA\", \"ACGT\", {}) === BioSequence(\"DNA\", \"ACGT\")", //
        "True");
    check("InputForm(BioSequence(\"DNA\", \"ACGT\", {{1, 4}}))", //
        "BioSequence(\"DNA\",\"ACGT\",{{1,4}})");
    check("BioSequenceQ(BioSequence(\"DNA\", \"ACGT\", 7))", //
        "False");
  }

  @Test
  public void testTranslateDegenerateCodons() {
    // GCN is always alanine, RAY aspartic acid or asparagine, SAR glutamic acid or glutamine
    check("BioSequenceTranslate(BioSequence(\"DNA\", \"GCNTAGMGRRAYSARNNN\"))", //
        "BioSequence[Type: Peptide, Content: A.RBZX (6 letters)]");
    check("BioSequenceTranslate(BioSequence(\"DNA\", \"\"))", //
        "BioSequence[Type: Peptide, Content:  (0 letters)]");
  }

  @Test
  public void testBackTranslateStopAndDegenerateLetters() {
    check("BioSequenceBackTranslateList(BioSequence(\"Peptide\", \"W*\"))", //
        "{BioSequence[Type: DNA, Content: TGGTAR (6 letters)],"
            + "BioSequence[Type: DNA, Content: TGGTGA (6 letters)]}");
    // B has the two codons of aspartic acid and the two of asparagine
    check("BioSequenceBackTranslateList(BioSequence(\"Peptide\", \"WB\"))", //
        "{BioSequence[Type: DNA, Content: TGGRAY (6 letters)]}");
    check("Length(BioSequenceBackTranslateList(BioSequence(\"Peptide\", \"X\")))", //
        "4");
  }

  @Test
  public void testPeptideInstances() {
    check("BioSequenceInstances(BioSequence(\"Peptide\", \"KJ\"))", //
        "{BioSequence[Type: Peptide, Content: KI (2 letters)],"
            + "BioSequence[Type: Peptide, Content: KL (2 letters)]}");
    check("Length(BioSequenceInstances(BioSequence(\"Peptide\", \"X\")))", //
        "22");
  }

  @Test
  public void testProperties() {
    check("BioSequence(\"DNA\", \"acgt\")[\"SequenceString\"]", //
        "ACGT");
    check("BioSequence(\"CircularRNA\", \"acguu\")[\"SequenceLength\"]", //
        "5");
    check("BioSequence(\"DNA\", \"ACGT\", {{1, 4}})[\"SequenceBondList\"]", //
        "{{1,4}}");
    check("InputForm(BioSequence(\"DNA\", \"ACGT\")[\"NoProperty\"])", //
        "BioSequence(\"DNA\",\"ACGT\",{})[\"NoProperty\"]");
  }

  @Test
  public void testInvalidBonds() {
    check("BioSequenceQ(BioSequence(\"DNA\", \"ACGT\", {{1, 9}}))", //
        "False");
    check("BioSequenceQ(BioSequence(\"DNA\", \"ACGT\", {{0, 2}}))", //
        "False");
  }

  @Test
  public void testBioSequenceModifyCircular() {
    check("BioSequenceModify(\"MakeCircular\", BioSequence(\"DNA\", \"ACGT\"))", //
        "BioSequence[Type: CircularDNA, Content: ACGT (4 letters)]");
    check("BioSequenceModify(\"MakeLinear\", BioSequence(\"CircularDNA\", \"ACGT\"))", //
        "BioSequence[Type: DNA, Content: ACGT (4 letters)]");
  }

  @Test
  public void testBioSequenceModifyDropToStartCodon() {
    check("BioSequenceModify(\"DropToStartCodon\", BioSequence(\"DNA\", \"CCATGGCA\"))", //
        "BioSequence[Type: DNA, Content: ATGGCA (6 letters)]");
  }

  @Test
  public void testTranslationTables() {
    // UGA is a stop in the standard table and tryptophan in the mitochondria of vertebrates
    check("BioSequenceTranslate(BioSequence(\"DNA\",\"CCATGA\"),Automatic)", //
        "BioSequence[Type: Peptide, Content: P. (2 letters)]");
    check("BioSequenceTranslate(BioSequence(\"DNA\",\"CCATGA\"),"
        + "Entity(\"GeneticTranslationTable\",\"VertebrateMitochondrial\"))", //
        "BioSequence[Type: Peptide, Content: PW (2 letters)]");
    // a table of its own, without the codon AAA
    check("BioSequenceTranslate(BioSequence(\"DNA\",\"CCATGAAAA\"),"
        + "<|\"CCA\"->\"K\",\"TGA\"->\"L\"|>)", //
        "BioSequence[Type: Peptide, Content: KLX (3 letters)]");
    // the 64 letters in the order T, C, A, G
    check("BioSequenceTranslate(BioSequence(\"DNA\",\"TTTTTCGGG\"),"
        + "\"ACDEFGHIKLMNPQRSTVWYACDEFGHIKLMNPQRSTVWYACDEFGHIKLMNPQRSTVWYACD*\")", //
        "BioSequence[Type: Peptide, Content: AC. (3 letters)]");
  }

  @Test
  public void testRandomInstance() {
    // nothing to choose
    check("RandomInstance(BioSequence(\"DNA\",\"ACGT\"))", //
        "BioSequence[Type: DNA, Content: ACGT (4 letters)]");
    check("s=RandomInstance(BioSequence(\"DNA\",\"RRRRRRRR\"),50);"
        + "Union(Flatten(Characters(#[\"SequenceString\"])&/@s))", //
        "{A,G}");
    check("Complement(Characters(RandomInstance(BioSequence(\"RNA\",300))[\"SequenceString\"]),"
        + "{\"A\",\"C\",\"G\",\"U\"})", //
        "{}");
    check("RandomInstance(BioSequence(\"DNA\",40),RandomSeeding->11)==="
        + "RandomInstance(BioSequence(\"DNA\",40),RandomSeeding->11)", //
        "True");
    check("RandomInstance(7)", //
        "RandomInstance(7)");
  }

  @Test
  public void testOrderOfSequences() {
    check("Union({BioSequence(\"DNA\",\"TTG\"),BioSequence(\"DNA\",\"ACG\"),BioSequence(\"RNA\",\"ACG\"),"
        + "BioSequence(\"DNA\",\"TTG\")})", //
        "{BioSequence[Type: DNA, Content: ACG (3 letters)],"
            + "BioSequence[Type: DNA, Content: TTG (3 letters)],"
            + "BioSequence[Type: RNA, Content: ACG (3 letters)]}");
    check("Length(Union({BioSequence(\"DNA\",\"ACGT\"),BioSequence(\"DNA\",\"ACGT\",{{1,4}})}))", //
        "2");
  }

  @Test
  public void testClusterClassifyOfSequences() {
    check("c=ClusterClassify({BioSequence(\"DNA\",\"ACGTACGT\"),BioSequence(\"DNA\",\"ACGTACGA\"),"
        + "BioSequence(\"DNA\",\"TTTTGGGG\"),BioSequence(\"DNA\",\"TTTTGGGC\")},2);"
        + "{c[BioSequence(\"DNA\",\"ACGTACGG\")],c[{BioSequence(\"DNA\",\"TTTTGGGA\"),\"ACGT\"}]}", //
        "{1,{2,1}}");
  }
}
