package org.matheclipse.bio.system;

import org.junit.jupiter.api.Test;

/** The FASTA format in <code>ImportString</code> and <code>ExportString</code>. */
public class BioSequenceFormatTest extends AbstractTestCase {

  @Test
  public void testImportNucleotides() {
    check("ImportString(\">s1 first\\nACGTNR\\n>s2\\nACG\\nU\\n\", {\"FASTA\", \"BioSequence\"})", //
        "{BioSequence[Type: DNA, Content: ACGTNR (6 letters)],"
            + "BioSequence[Type: RNA, Content: ACGU (4 letters)]}");
  }

  @Test
  public void testImportPeptides() {
    // MSTA alone could be read as degenerate DNA; the file as a whole can't
    check("ImportString(\">p1\\nMTEYKLVV\\nVGA\\n>p2\\nMSTA\", {\"FASTA\", \"BioSequence\"})", //
        "{BioSequence[Type: Peptide, Content: MTEYKL-VGA (11 letters)],"
            + "BioSequence[Type: Peptide, Content: MSTA (4 letters)]}");
  }

  @Test
  public void testAccession() {
    check("ImportString(\">sp|Q9ZZZ1|ABCD_HUMAN x\\nMKLV\\n>gi|42|gb|AB000042.1| y\\nMKLV\\n"
        + ">pir||S99999\\nMKLV\\n>gnl|own|k7 z\\nMKLV\\n>plain|name z\\nMKLV\", "
        + "{\"FASTA\", \"Accession\"})", //
        "{Q9ZZZ1,AB000042.1,S99999,k7,None}");
  }

  @Test
  public void testElements() {
    String text = "\">k one\\nacgt\\n>k\\nGG CC\\nA\"";
    check("ImportString(" + text + ", {\"FASTA\", \"Header\"})", //
        "{k one,k}");
    check("ImportString(" + text + ", {\"FASTA\", \"Sequence\"})", //
        "{ACGT,GGCCA}");
    check("ImportString(" + text + ", {\"FASTA\", \"LabeledData\"})", //
        "{k one->ACGT,k->GGCCA}");
    check("ImportString(" + text + ", {\"FASTA\", \"Length\"})", //
        "{4,5}");
    // the default element
    check("ImportString(" + text + ", \"FASTA\")", //
        "{ACGT,GGCCA}");
    check("ImportString(" + text + ", {\"FASTA\", \"Data\"})", //
        "{{k one,k},{ACGT,GGCCA}}");
    check("ImportString(" + text + ", {\"FASTA\", \"Plaintext\"})", //
        "{acgt\n,GG CC\nA\n}");
    check("ImportString(" + text + ", {\"FASTA\", \"Elements\"})", //
        "{Accession,BioSequence,Data,Header,LabeledData,Length,Plaintext,Sequence}");
    // two records with the same header are both kept
    check("Length(ImportString(" + text + ", {\"FASTA\", \"BioSequence\"}))", //
        "2");
  }

  @Test
  public void testExport() {
    check("ExportString({\"r1 first\" -> BioSequence(\"Peptide\", \"MKLV\"), "
        + "\"r2\" -> BioSequence(\"RNA\", \"ACGU\")}, \"FASTA\")", //
        ">r1 first\nMKLV\n>r2\nACGU\n");
    check("ExportString({BioSequence(\"DNA\", \"ACGT\"), BioSequence(\"DNA\", \"GG\")}, \"FASTA\")", //
        ">Sequence 1\nACGT\n>Sequence 2\nGG\n");
    check("ExportString(\"GATTACA\", \"FASTA\")", //
        ">Sequence 1\nGATTACA\n");
    check("ExportString(3, \"FASTA\")", //
        "ExportString(3,FASTA)");
  }

  @Test
  public void testLongSequenceRoundTrip() {
    check("ImportString(ExportString(BioSequence(\"DNA\", 150), \"FASTA\"), {\"FASTA\", \"Length\"})", //
        "{150}");
  }
}
