package org.matheclipse.core.system;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;

/**
 * User entity stores, file, stream and environment functions, random dates, Interpreter,
 * FormulaLookup, XML import and the Mathieu groups.
 */
@Isolated("switches the file access of the JVM on")
public class EntityStoreIOSystemTest extends ExprEvaluatorTestCase {

  private static final String TOOLS = "tools = EntityStore(\"tool\" -> <|" //
      + "\"Entities\" -> <|\"saw\" -> <|\"teeth\" -> 24, \"length\" -> 50|>," //
      + " \"file\" -> <|\"teeth\" -> 0|>|>," //
      + " \"Properties\" -> <|\"teeth\" -> <||>, \"length\" -> <||>," //
      + " \"halfLength\" -> <|\"DefaultFunction\" -> (EntityValue(#, \"length\")/2 &)|>|>," //
      + " \"EntityClasses\" -> <|\"smooth\" -> <|\"Entities\" -> {\"file\"}|>|>|>);";

  @Test
  public void testEntityStore() {
    check("EntityStore(\"widget\")", //
        "EntityStore(<|Types-><|widget-><||>|>|>)");
    check("EntityStore({\"widget\", \"gadget\"})", //
        "EntityStore(<|Types-><|widget-><||>,gadget-><||>|>|>)");
    // the properties the entities have values for are declared
    check("EntityStore(\"widget\" -> <|\"Entities\" -> <|\"w1\" -> <|\"size\" -> 3|>|>|>)", //
        "EntityStore(<|Types-><|widget-><|Entities-><|w1-><|size->3|>|>,Properties-><|size-><||>|>|>|>|>)");
    check("EntityStore(42)", //
        "EntityStore(42)");

    check(TOOLS + "EntityRegister(tools)", //
        "{tool}");
    check("EntityList(\"tool\")", //
        "{Entity(tool,saw),Entity(tool,file)}");
    check("EntityValue(Entity(\"tool\", \"saw\"), \"teeth\")", //
        "24");
    check("Entity(\"tool\", \"saw\")[\"halfLength\"]", //
        "25");
    check("EntityValue(Entity(\"tool\", \"file\"), {\"teeth\", \"length\", \"weight\"})", //
        "{0,Missing(NotAvailable),Missing(UnknownProperty,{tool,weight})}");
    check("EntityValue(Entity(\"tool\", \"hammer\"), \"teeth\")", //
        "Missing(UnknownEntity,{tool,hammer})");
    // a property of the type is asked of each of its entities
    check("EntityValue(\"tool\", {\"EntityCount\", \"EntityClasses\"})", //
        "{{Missing(UnknownProperty,{tool,EntityCount}),{}},{Missing(UnknownProperty,{tool,EntityCount}),{EntityClass(tool,smooth)}}}");
    check("EntityValue(\"tool\", \"Properties\")", //
        "{EntityProperty(tool,halfLength),EntityProperty(tool,length),EntityProperty(tool,teeth)}");
    check("EntityProperties(Entity(\"tool\", \"saw\"))", //
        "{EntityProperty(tool,halfLength),EntityProperty(tool,length),EntityProperty(tool,teeth)}");
    check("EntityValue(EntityClass(\"tool\", \"smooth\"), \"teeth\")", //
        "{0}");
    check("EntityClassList(\"tool\")", //
        "{EntityClass(tool,smooth)}");
    check("EntityList(EntityClass(\"tool\", \"smooth\"))", //
        "{Entity(tool,file)}");
    check("CanonicalName({Entity(\"tool\", \"saw\"), EntityProperty(\"tool\", \"teeth\"), "
        + "EntityClass(\"tool\", \"smooth\")})", //
        "{saw,teeth,smooth}");
    check("CanonicalName(x)", //
        "CanonicalName(x)");
    check("Length(EntityStores())", //
        "1");
    check("EntityUnregister(\"tool\")", //
        "");
    check("EntityUnregister(\"tool\")", //
        "");
    check("EntityList(\"tool\")", //
        "EntityList(tool)");
    check("EntityStores()", //
        "{}");
  }

  @Test
  public void testEntityInstance() {
    // an amount of an entity stays as it is
    check("EntityInstance(Entity(\"tool\", \"nail\"), Quantity(3, \"Kilograms\"))", //
        "EntityInstance(Entity(tool,nail),Quantity(3,\"Kilograms\"))");
    check("EntityInstance(Entity(\"tool\", \"nail\"), {\"finish\" -> \"zinc\"})", //
        "EntityInstance(Entity(tool,nail),{finish->zinc})");
    check("EntityInstance(Entity(\"tool\", \"nail\"))", //
        "EntityInstance(Entity(tool,nail))");
    check(TOOLS + "EntityRegister(tools)", //
        "{tool}");
    // the instance has the type of its entity
    check("EntityProperties(EntityInstance(Entity(\"tool\", \"saw\"), Quantity(2, \"Kilograms\")))", //
        "{EntityProperty(tool,halfLength),EntityProperty(tool,length),EntityProperty(tool,teeth)}");
    check("EntityClassList(EntityInstance(Entity(\"tool\", \"saw\"), 2))", //
        "{EntityClass(tool,smooth)}");
    // qualifier rules answer as the entity; a store has no data per amount; another qualifier is
    // unknown
    check("EntityValue(EntityInstance(Entity(\"tool\", \"saw\"), Quantity(5, \"Grams\")), "
        + "\"teeth\")", //
        "EntityValue(EntityInstance(Entity(tool,saw),Quantity(5,\"Grams\")),teeth)");
    check("EntityValue(EntityInstance(Entity(\"tool\", \"saw\"), 2), \"teeth\")", //
        "Missing(UnknownEntityInstanceQualifier,2)");
    check("EntityInstance(Entity(\"tool\", \"saw\"), 2)[\"teeth\"]", //
        "Missing(UnknownEntityInstanceQualifier,2)");
    check("EntityValue({Entity(\"tool\", \"file\"), EntityInstance(Entity(\"tool\", \"saw\"), "
        + "{\"finish\" -> \"zinc\"})}, {\"teeth\", \"length\"})", //
        "{{0,Missing(NotAvailable)},{24,50}}");
    check("EntityUnregister(\"tool\")", //
        "");
    check("Attributes(EntityInstance)", //
        "{Protected,ReadProtected}");
  }

  @Test
  public void testEntityInstanceOfDataFunction() {
    check("EntityValue(EntityInstance(Entity(\"Element\", \"Copper\"), Quantity(3, \"Grams\")), "
        + "{\"AtomicNumber\", \"Mass\"})", //
        "{29,Missing(UnknownProperty,{Element,Mass})}");
    check("EntityValue(EntityInstance(Entity(\"Element\", \"Copper\"), "
        + "{\"Pressure\" -> Quantity(2, \"Bars\")}), \"AtomicNumber\")", //
        "29");
    check("EntityValue(EntityInstance(Entity(\"Element\", \"Copper\"), 7), \"AtomicNumber\")", //
        "Missing(UnknownEntityInstanceQualifier,7)");
    check("EntityInstance(Entity(\"Element\", \"Copper\"), Quantity(3, \"Grams\"))[\"AtomicNumber\"]", //
        "29");
  }

  @Test
  public void testEntityPropertiesOfDataFunction() {
    check("Take(EntityProperties(\"Element\"), 2)", //
        "{EntityProperty(Element,AtomicMass),EntityProperty(Element,AtomicNumber)}");
  }

  @Test
  public void testStreams() {
    check("st = StringToStream(\"alpha beta gamma delta\");" //
        + "Read(st, Word)", //
        "alpha");
    check("SetStreamPosition(st, 11)", //
        "11");
    check("Read(st, Word)", //
        "gamma");
    check("SetStreamPosition(st, 0);Skip(st, Word, 2);Read(st, Word)", //
        "gamma");
    check("Skip(st, Word, 3)", //
        "EndOfFile");
    check("SetStreamPosition(st, Infinity)", //
        "22");
    check("SetStreamPosition(st, 50)", //
        "22");
    check("SetStreamPosition(st, -6)", //
        "16");
    check("Read(st, Word)", //
        "delta");
    check("Length(Streams()) >= 3", //
        "True");
    check("Close(st);MemberQ(Streams(), st)", //
        "False");
    check("Streams(\"stdout\") // Length", //
        "1");
  }

  @Test
  public void testFilesAndEnvironment() throws IOException {
    Config.FILESYSTEM_ENABLED = true;
    Path directory = Files.createTempDirectory("symja-io-test");
    String name = directory.toString().replace("\\", "\\\\");
    check("SetDirectory(\"" + name + "\");", //
        "");
    try {
      check("fp = FileNameJoin({Directory(), \"put.m\"});" //
          + "Put(a+b, fp);PutAppend(c^3, fp);PutAppend({7}, x, fp);Get(fp)", //
          "x");
      check("ReadString(fp)", //
          "a+b\n" //
              + "c^3\n" //
              + "{7}\n" //
              + "x\n");
      check("FileNameTake(FindFile(\"put.m\"))", //
          "put.m");
      check("FindFile(\"missing.m\")", //
          "$Failed");
      check("FindFile(7)", //
          "FindFile(7)");
      check("CreateDirectory(\"one\");FileNameTake(RenameDirectory(\"one\", \"two\"))", //
          "two");
      check("DirectoryQ(\"one\")", //
          "False");
      check("CreateDirectory(\"three\");RenameDirectory(\"two\", \"three\")", //
          "$Failed");
      check("RenameDirectory(\"none\", \"four\")", //
          "$Failed");
      check("CreateDirectory(\"full\");Put(1, FileNameJoin({\"full\", \"x.m\"}));" //
          + "{DeleteDirectory(\"full\"), DirectoryQ(\"full\"), " //
          + "DeleteDirectory(\"full\", DeleteContents -> True), DirectoryQ(\"full\")}", //
          "{$Failed,True,Null,False}");

      check("SetEnvironment(\"SYMJA_IO_TEST\" -> \"on\")", //
          "");
      check("Environment(\"SYMJA_IO_TEST\")", //
          "on");
      check("GetEnvironment({\"SYMJA_IO_TEST\", \"SYMJA_IO_UNSET\"})", //
          "{SYMJA_IO_TEST->on,SYMJA_IO_UNSET->None}");
      check("MemberQ(GetEnvironment(), \"SYMJA_IO_TEST\" -> \"on\")", //
          "True");
      check("SetEnvironment(\"SYMJA_IO_TEST\" -> None);GetEnvironment(\"SYMJA_IO_TEST\")", //
          "SYMJA_IO_TEST->None");
      check("SetEnvironment(5)", //
          "SetEnvironment(5)");
    } finally {
      check("ResetDirectory();", //
          "");
    }
  }

  @Test
  public void testRandomDate() {
    check("SeedRandom(17);rd = RandomDate(DateObject({2022, 7, 9}));" //
        + "{DateObject(rd, \"Day\"), rd(\"Granularity\")}", //
        "{DateObject({2022,7,9},Day,Gregorian,0.0),Instant}");
    check("dates = RandomDate({DateObject({2023, 1, 1}), DateObject({2023, 1, 10})}, 20, " //
        + "DateGranularity -> \"Day\");" //
        + "{Length(dates), Union(Map(#(\"Granularity\") &, dates))," //
        + " AllTrue(dates, DateWithinQ(DateInterval({DateObject({2023,1,1}), " //
        + "DateObject({2023,1,10})}), #) &)}", //
        "{20,{Day},True}");
    // a period of more than 292 years has more nanoseconds than a machine integer holds
    check("dates = RandomDate({DateObject({1500, 1, 1}), DateObject({2000, 1, 1})}, 20, " //
        + "DateGranularity -> \"Day\");" //
        + "AllTrue(dates, DateWithinQ(DateInterval({DateObject({1500,1,1}), " //
        + "DateObject({2000,1,1})}), #) &)", //
        "True");
    check("Dimensions(RandomDate(DateObject({2020}), {3, 2}, DateGranularity -> \"Month\"))", //
        "{3,2}");
    check("RandomDate({2020}, 3)", //
        "RandomDate({2020},3)");
    check("RandomDate(\"2024-02-10\")", //
        "RandomDate(2024-02-10)");
    check("Length(RandomDate(5))", //
        "5");
    // the end of the second day is the start of the first
    check("RandomDate({DateObject({2023, 5, 2}), DateObject({2023, 5, 1})})", //
        "DateObject({2023,5,2,0,0,0},Instant,Gregorian,0.0)");
    check("tms = RandomTime({TimeObject({8, 0}), TimeObject({8, 59})}, 10, " //
        + "DateGranularity -> \"Minute\");" //
        + "Union(Map(#(\"Hour\") &, tms))", //
        "{8}");
    check("RandomTime(TimeObject({21}))(\"Hour\")", //
        "21");
    check("DateDifference(Today, Tomorrow)", //
        "Quantity(1,\"Days\")");
    check("Tomorrow(\"Granularity\")", //
        "Day");
  }

  @Test
  public void testInterpreter() {
    check("Interpreter(\"Integer\")[\" +305 \"]", //
        "305");
    check("Interpreter(\"Integer\")[\"3.05\"]", //
        "Failure(InterpretationFailure,<|MessageTemplate:>Interpreter::numberwhole,MessageParameters-><|Input->3.05|>,Input->3.05,Type->Integer|>)");
    check("Interpreter(\"Number\")[{\"-8\", \"1.5e2\"}]", //
        "{-8,150.0}");
    check("Interpreter(\"Number\")[\"5/6\"][[1]]", //
        "InterpretationFailure");
    check("Interpreter(\"Real\")[\"12\"]", //
        "12.0");
    check("Interpreter(\"Boolean\")[{\"no\", \"TRUE\"}]", //
        "{False,True}");
    check("Interpreter(\"Date\")[\"2019-11-23\"]", //
        "DateObject({2019,11,23},Day)");
    check("Interpreter(\"Expression\")[\"Cos(0) + q\"]", //
        "1+q");
    check("Interpreter(\"Expression\")[\"2*\"]", //
        "Failure(RestrictionFailure,<|MessageTemplate:>Interpreter::syntax,MessageParameters-><|Input->2*|>,Input->2*,Type->Expression|>)");
    check("Interpreter(\"Integer\" | \"Boolean\")[{\"yes\", \"17\"}]", //
        "{True,17}");
    check("Interpreter({\"red\", \"green\"})[\"green\"]", //
        "green");
    // a choice has to be given with the same case
    check("Interpreter({\"red\", \"green\"})[\"Green\"]", //
        "Failure(RestrictionFailure,<|MessageTemplate:>Interpreter::choice,MessageParameters-><|Choices->red or green,Value->Green,Input->Green|>,Choices->{red,green},Value->Green,Input->Green,Type->Choices|>)");
    check("Interpreter({\"red\", \"green\"})[\" green\"][[1]]", //
        "RestrictionFailure");
    check("Interpreter(\"Date\")[\"xyz\"]", //
        "Failure(InterpretationFailure,<|MessageTemplate:>Interpreter::semantictype,MessageParameters-><|Type->date,Input->xyz|>,Type->Date,Input->xyz|>)");
    check("Interpreter({\"Integer\", \"Boolean\", \"Date\"})[\"yes\"]", //
        "Failure(RestrictionFailure,<|MessageTemplate:>Interpreter::choice,MessageParameters-><|Choices->Integer, Boolean or Date,Value->yes,Input->yes|>,Choices->{Integer,Boolean,Date},Value->yes,Input->yes,Type->Choices|>)");
    check("fl = Interpreter(\"String\")[42]; {fl[[1]], Keys(fl[[2]]), fl[[2, \"Input\"]]}", //
        "{InterpretationFailure,{MessageTemplate,MessageParameters,Input,Type},42}");
    check("Interpreter(\"Integer\")[42]", //
        "42");
    check("Interpreter(\"Planet\")[\"Mars\"]", //
        "Interpreter(Planet)[Mars]");
  }

  @Test
  public void testFormulaLookup() {
    check("FormulaLookup(\"power\")", //
        "{ElectricPower}");
    check("FormulaLookup(\"mass\", 2)", //
        "{KineticEnergy,Momentum}");
    check("FormulaLookup(\"no such formula\")", //
        "{}");
    check("Length(FormulaLookup(All)) == Length(FormulaData())", //
        "True");
  }

  @Test
  public void testImportXML() {
    check("ImportString(\"<list n=\\\"2\\\"><item>p</item>q<item/></list>\", \"XML\")", //
        "XMLObject(Document)[{},XMLElement(list,{n->2},{XMLElement(item,{},{p}),q,XMLElement(item,{},{})}),{}]");
    // comments and processing instructions inside the root are dropped, CDATA is text
    check("ImportString(\"<?xml version=\\\"1.0\\\"?><z><!-- note --><![CDATA[a&b]]><?pi data?></z>\", "
        + "\"XML\")", //
        "XMLObject(Document)[{XMLObject(Declaration)[Version->1.0]},XMLElement(z,{},{a&b}),{}]");
    check("ImportString(\"<!-- before --><r>  one   two  </r><!-- after -->\", \"XML\")", //
        "XMLObject(Document)[{XMLObject(Comment)[ before ]},XMLElement(r,{},{one two}),{XMLObject(Comment)[ after ]}]");
    check("ImportString(\"<a xmlns:p=\\\"urn:x\\\"><p:b p:c=\\\"1\\\"/></a>\", \"XML\")", //
        "XMLObject(Document)[{},XMLElement(a,{{http://www.w3.org/2000/xmlns/,p}->urn:x},{XMLElement({urn:x,b},{{urn:x,c}->1},{})}),{}]");
    check("ImportString(\"<!DOCTYPE r [<!ENTITY e \\\"inner\\\">]><r>&e;</r>\", \"XML\")", //
        "XMLObject(Document)[{XMLObject(Doctype)[r,InternalSubset-><!ENTITY e 'inner'>]},XMLElement(r,{},{inner}),{}]");
    check("ImportString(\"<a><b></a>\", \"XML\")", //
        "$Failed");
    // an external entity is not read
    check("ImportString(\"<!DOCTYPE z [<!ENTITY ext SYSTEM \\\"file:///nonexistent\\\">]>"
        + "<z>&ext;</z>\", \"XML\")", //
        "XMLObject(Document)[{XMLObject(Doctype)[z,InternalSubset-><!ENTITY ext SYSTEM \"file:///nonexistent\">]},XMLElement(z,{},{}),{}]");
  }

  @Test
  public void testMathieuGroups() {
    check("Map(GroupOrder, {MathieuGroupM11(), MathieuGroupM12(), MathieuGroupM22(), "
        + "MathieuGroupM23(), MathieuGroupM24()})", //
        "{7920,95040,443520,10200960,244823040}");
    check("GroupGenerators(MathieuGroupM11())", //
        "{Cycles({{2,10},{4,11},{5,7},{8,9}}),Cycles({{1,4,3,8},{2,5,6,9}})}");
    check("GroupOrbits(MathieuGroupM23())", //
        "{{1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,21,22,23}}");
    check("GroupElementQ(MathieuGroupM12(), Cycles({{1, 2}}))", //
        "False");
  }

  @Test
  public void testGroupElementPosition() {
    check("el = GroupElements(AlternatingGroup(5));" //
        + "GroupElementPosition(AlternatingGroup(5), el) == Range(60)", //
        "True");
    check("el = GroupElements(MathieuGroupM11());" //
        + "GroupElementPosition(MathieuGroupM11(), el[[{1, 99, 4321, 7920}]])", //
        "{1,99,4321,7920}");
    check("GroupElementPosition(CyclicGroup(6), Cycles({{1, 2}}))", //
        "GroupElementPosition(CyclicGroup(6),Cycles({{1,2}}))");
    check("gen = Last(GroupGenerators(MathieuGroupM24()));" //
        + "pos = GroupElementPosition(MathieuGroupM24(), gen);" //
        + "1 <= pos <= GroupOrder(MathieuGroupM24())", //
        "True");
    check("GroupElementPosition(SymmetricGroup(4), Cycles({{1, 3, 4}}))", //
        "16");
  }
}
