package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Enclose</code>, the <code>Confirm</code> functions and <code>Failure</code> properties. */
public class ConfirmFunctionsTest extends ExprEvaluatorTestCase {

  @Test
  public void testConfirmPassesValues() {
    check("Enclose(Confirm(7)+1)", //
        "8");
    check("Enclose(ConfirmBy(12, EvenQ)/4)", //
        "3");
    check("Enclose(ConfirmMatch({3,u}, {_Integer, _Symbol}))", //
        "{3,u}");
    check("Enclose(ConfirmAssert(5>2); ok)", //
        "ok");
    check("Enclose(ConfirmQuiet(2+3))", //
        "5");
  }

  @Test
  public void testConfirmFailures() {
    check("Enclose(Confirm($Failed); never)", //
        "Failure(ConfirmationFailed,<|MessageTemplate->`` encountered.,MessageParameters:>{$Failed},ConfirmationType->Confirm,Expression:>$Failed,Information->Null|>)");
    check("Enclose(ConfirmBy(9, EvenQ))", //
        "Failure(ConfirmationFailed,<|MessageTemplate->``[``] did not return True.,MessageParameters:>{EvenQ,\n9},ConfirmationType->ConfirmBy,Expression:>9,Information->Null,Function->EvenQ|>)");
    check("Enclose(ConfirmMatch(v, _Integer))", //
        "Failure(ConfirmationFailed,<|MessageTemplate->`` does not match ``.,MessageParameters:>{v,_Integer},ConfirmationType->ConfirmMatch,Expression:>v,Information->Null,Pattern->_Integer|>)");
    check("Enclose(ConfirmAssert(1>3))", //
        "Failure(ConfirmationFailed,<|MessageTemplate->Assertion `` failed.,MessageParameters:>{\n1>3},ConfirmationType->ConfirmAssert,Expression:>False,Information->Null,Test:>False,HeldTest->Hold(\n1>3)|>)");
    check("Enclose(ConfirmQuiet(1/0); never)", //
        "Failure(ConfirmationFailed,<|MessageTemplate->`` produced a message on evaluation.,MessageParameters:>{1/\n0},ConfirmationType->ConfirmQuiet,Expression:>Hold(1/0),Information->Null,HeldExpression->Hold(1/\n0),HeldMessageName->Hold(Power::infy)|>)");
    check("Enclose(Confirm(Missing(\"Gone\"), \"lookup failed\"))", //
        "Failure(ConfirmationFailed,<|MessageTemplate->lookup failed,MessageParameters->{},ConfirmationType->Confirm,Expression:>Missing(Gone),Information->lookup failed|>)");
  }

  @Test
  public void testFailureProperties() {
    check("Enclose(ConfirmBy(9, EvenQ), \"Message\")", //
        "EvenQ[9] did not return True.");
    check("Enclose(ConfirmMatch(v, _Integer), \"Pattern\")", //
        "_Integer");
    check("Enclose(ConfirmAssert(1>3), #(\"Tag\")&)", //
        "ConfirmationFailed");
    check("f=Enclose(Confirm($Failed)); {f(\"ConfirmationType\"), f(\"Expression\"), f(\"unknownKey\")}", //
        "{Confirm,$Failed,Missing(NotAvailable,unknownKey)}");
    check("Enclose(Confirm($Aborted), \"Properties\")", //
        "Failure(ConfirmationFailed,<|MessageTemplate->`` encountered.,MessageParameters:>{$Aborted},ConfirmationType->Confirm,Expression:>$Aborted,Information->Null|>)");
  }

  @Test
  public void testNamedMessageParameters() {
    check("Success(\"Saved\", <|\"MessageTemplate\" -> \"Wrote `Lines` lines to `File`\", "
        + "\"MessageParameters\" -> <|\"File\" -> \"a.txt\", \"Lines\" -> 12|>|>)[\"Message\"]", //
        "Wrote 12 lines to a.txt");
    check("Failure(\"Range\", <|\"MessageTemplate\" -> \"`Value` is not below `Limit`\", "
        + "\"MessageParameters\" -> <|\"Value\" -> x^2, \"Limit\" -> 3/4|>|>)[\"Message\"]", //
        "x^2 is not below 3/4");
    // a name without a parameter leaves no text
    check("Failure(\"Range\", <|\"MessageTemplate\" -> \"`Value`, `Other`.\", "
        + "\"MessageParameters\" -> <|\"Value\" -> 5|>|>)[\"Message\"]", //
        "5, .");
    // numbers as keys, and a name with a list of parameters
    check("Failure(\"Range\", <|\"MessageTemplate\" -> \"`2` and `1`\", "
        + "\"MessageParameters\" -> <|1 -> a, 2 -> b|>|>)[\"Message\"]", //
        "b and a");
    check("Failure(\"Range\", <|\"MessageTemplate\" -> \"`` and `Value`\", "
        + "\"MessageParameters\" -> {a, b}|>)[\"Message\"]", //
        "a and ");
  }

  @Test
  public void testTags() {
    check("Enclose(Enclose(Confirm($Failed, \"i\", t1), \"Tag\"), \"Expression\", t1)", //
        "$Failed");
    check("Enclose(Confirm(Failure(\"x\", <||>), \"j\", t2), \"Information\", t2)", //
        "j");
    // Catch does not intercept a failed confirmation
    check("Enclose(Catch(Confirm($Failed)), \"ConfirmationType\")", //
        "Confirm");
  }

  @Test
  public void testWithoutEnclose() {
    check("Confirm($Failed)", //
        "Failure(confirmnotag,<|MessageTemplate:>Confirm::confirmnotag,MessageParameters:>{Confirm},HeldInput->Hold(Confirm($Failed))|>)");
    check("Confirm(5)", //
        "Failure(confirmnotag,<|MessageTemplate:>Confirm::confirmnotag,MessageParameters:>{Confirm},HeldInput->Hold(Confirm(\n5))|>)");
  }

  @Test
  public void testException() {
    check("Exception(\"overflow\")", //
        "Exception({overflow},<|ExceptionValidated->True,ExceptionAPIVersion->1|>)");
    check("e = Exception({\"io\", disk}, {7, 8}); {e(\"ExceptionPayload\"), e(\"Foo\")}", //
        "{{7,8},Missing(NotAvailable,Foo)}");
    // an exception object as only argument is that object
    check("Exception(Exception(\"net\", 5)) === Exception(\"net\", 5)", //
        "True");
    check("e = Exception(\"net\", 5); {Exception @@ e === e, Head(Exception(e, 6)), "
        + "Length(Exception(e, 6))}", //
        "{True,Exception,2}");
    check("Exception()", //
        "Exception()");
    check("Exception(\"disk\", 4, 5)", //
        "Exception(disk,4,5)");
    // an association is the data of the exception
    check("Exception({\"disk\"}, <|\"code\" -> 12|>)", //
        "Exception({disk},<|code->12,ExceptionValidated->True,ExceptionAPIVersion->1|>)");
    check("Exception(\"disk\", <||>)", //
        "Exception({disk},<|ExceptionValidated->True,ExceptionAPIVersion->1|>)");
    check("Exception({\"disk\"}, <|\"ExceptionValidated\" -> True|>)", //
        "Exception({disk},<|ExceptionValidated->True|>)");
    // the system keys of given data are replaced; Exception::rsrvd warns about ExceptionAPIVersion
    check("Exception(\"disk\", <|\"ExceptionValidated\" -> False, \"code\" -> 1|>)", //
        "Exception({disk},<|code->1,ExceptionValidated->True,ExceptionAPIVersion->1|>)");
    check("Exception(\"disk\", <|\"ExceptionAPIVersion\" -> \"9\", \"code\" -> 1|>)", //
        "Exception({disk},<|code->1,ExceptionValidated->True,ExceptionAPIVersion->1|>)");
    check("Exception(\"disk\", <|\"ExceptionTagList\" -> {x}, \"code\" -> 1, \"ExceptionTag\" -> y|>)", //
        "Exception({disk},<|code->1,ExceptionValidated->True,ExceptionAPIVersion->1|>)");
    check("Exception(\"disk\", <|\"MessageTemplate\" -> \"code `1` at `2`\", "
        + "\"MessageParameters\" -> {12, x}|>)[\"Message\"]", //
        "code 12 at x");
    check("Exception(\"disk\", 9) /. Exception(t_, a_) :> {t, Keys(a)}", //
        "{{disk},{ExceptionPayload,ExceptionValidated,ExceptionAPIVersion}}");
    // Exception: The construction of the untagged exception from general expression 3/4 ...
    check("e = Exception(3/4); {e[[1]], e(\"FailingPayload\"), e(\"ErrorType\")}", //
        "{{ErrorHandlingException},3/4,UnttaggedExceptionPayload}");
    check("e = Exception({}); {e[[1]], e(\"FailingPayload\")}", //
        "{{ErrorHandlingException},{}}");
    check("Exception({\"disk\", 8})[[1]]", //
        "{ErrorHandlingException}");
    // pattern constructs without a pattern object are data
    check("{ExceptionQ(Exception(\"disk\", a | b)), Exception(\"disk\", <|\"k\" -> HoldPattern(x)|>)}", //
        "{True,Exception({disk},<|k->HoldPattern(x),ExceptionValidated->True,ExceptionAPIVersion->1|>)}");
    // an empty tag list is no exception, also with the validation key
    check("e = Exception({}, <|\"ExceptionValidated\" -> True|>); {ExceptionQ(e), e(\"ExceptionTag\")}", //
        "{False,Exception({},<|ExceptionValidated->True|>)[ExceptionTag]}");
    // with a second argument an untagged call stays unevaluated, without a message
    check("{Exception(3/4, 2), Exception({\"disk\", 8}, 2)}", //
        "{Exception(3/4,2),Exception({disk,8},2)}");
  }

  @Test
  public void testExceptionProperties() {
    check("e = Exception({\"net\", port}, {1, 2}); "
        + "{e(\"Tag\"), e(\"Tags\"), e(\"Message\"), e({\"ExceptionPayload\", \"ExceptionValidated\"})}", //
        "{{net,port},Missing(NotAvailable,Tags),An unknown exception occurred.,{{1,2},True}}");
    // the property list depends on the data
    check("Exception(\"net\")[\"Properties\"]", //
        "{Message,ExceptionTag,ExceptionTagList,ExceptionData,ExceptionAPIVersion,ExceptionFailure,ExceptionFailureTag}");
    check("Exception(\"net\", 4)[\"Properties\"]", //
        "{Message,ExceptionTag,ExceptionTagList,ExceptionData,ExceptionAPIVersion,ExceptionFailure,ExceptionPayload,ExceptionFailureTag}");
    check("e = Exception({\"net\", port}, {1, 2}); {e(\"ExceptionTag\"), e(\"ExceptionTagList\"), "
        + "e(\"ExceptionFailureTag\"), e(\"ExceptionAPIVersion\")}", //
        "{net,{net,port},net,1}");
    check("Exception({\"net\", port}, {1, 2})[\"ExceptionData\"]", //
        "<|ExceptionPayload->{1,2},ExceptionAPIVersion->1,ExceptionTag->net,ExceptionTagList->{net,port},ExceptionFailureTag->net|>");
    check("Exception({\"net\", port}, {1, 2})[\"ExceptionFailure\"] // InputForm", //
        "Failure(\"net\",<|\"ExceptionPayload\"->{1,2},\"ExceptionAPIVersion\"->\"1\",\"ExceptionTagList\"->{\"net\",port}|>)");
    check("Exception(\"net\", <|\"size\" -> 3|>)[\"Properties\"]", //
        "{Message,ExceptionTag,ExceptionTagList,ExceptionData,ExceptionAPIVersion,ExceptionFailure,size,ExceptionFailureTag}");
    // a given failure tag is kept and becomes the tag of the Failure
    check("e = Exception(\"net\", <|\"ExceptionFailureTag\" -> \"down\"|>); "
        + "{e(\"ExceptionFailureTag\"), e(\"ExceptionFailure\")}", //
        "{down,Failure(down,<|ExceptionAPIVersion->1,ExceptionTagList->{net}|>)}");
    check("Keys(Exception(3/4)[\"ExceptionData\"])", //
        "{ErrorType,ExceptionFailureTag,FailingFunction,FailingPayload,MessageTemplate,MessageParameters,ExceptionAPIVersion,ExceptionTag,ExceptionTagList}");
    check("Exception(3/4)[\"Properties\"]", //
        "{Message,ExceptionTag,ExceptionTagList,ExceptionData,ExceptionAPIVersion,ExceptionFailure,ErrorType,ExceptionFailureTag,FailingFunction,FailingPayload,MessageTemplate,MessageParameters}");
    // the failure of an untagged exception has the tag ErrorHandlingError
    check("e = Exception(3/4); {e(\"ExceptionTag\"), e(\"ExceptionFailureTag\"), "
        + "e(\"ExceptionFailure\")[[1]], Keys(e(\"ExceptionFailure\")[[2]])}", //
        "{ErrorHandlingException,ErrorHandlingError,ErrorHandlingError,{ErrorType,FailingFunction,FailingPayload,MessageTemplate,MessageParameters,ExceptionAPIVersion,ExceptionTagList}}");
    check("Exception(\"net\")[\"ExceptionPayload\"]", //
        "Missing(NotAvailable,ExceptionPayload)");
    check("Exception(3/4)[\"Message\"]", //
        "The construction of the untagged exception from general expression 3/4 is not supported. Please provide some exception tag.");
  }

  @Test
  public void testExceptionConfirm() {
    // Confirm treats an exception as a failure
    check("Enclose(Confirm(Exception(\"net\")))[\"ConfirmationType\"]", //
        "Confirm");
    check("Enclose(ConfirmBy(Exception(\"net\"), ExceptionQ))", //
        "Exception({net},<|ExceptionValidated->True,ExceptionAPIVersion->1|>)");
    check("{Catch(Throw(Exception(\"net\"))) === Exception(\"net\"), FailureQ(Exception(\"net\")), "
        + "MissingQ(Exception(\"net\"))}", //
        "{True,False,False}");
  }

  @Test
  public void testExceptionQ() {
    check("e = Exception({\"io\", disk});"
        + "{ExceptionQ(e), ExceptionQ(e, disk), ExceptionQ(e, \"net\"), ExceptionQ(17),"
        + " ExceptionQ(Exception({\"io\"}, <||>))}", //
        "{True,True,False,False,True}");
    // a list of tags: the exception has one of them
    check("e = Exception({\"io\", disk}); {ExceptionQ(e, {\"io\"}), ExceptionQ(e, {disk, \"io\"}), "
        + "ExceptionQ(e, {\"io\", \"net\"}), ExceptionQ(e, {\"net\", port}), ExceptionQ(e, \"IO\")}", //
        "{True,True,True,False,False}");
    // ExceptionQ::invpars: the second argument is not a tag or a non-empty list of tags
    check("{ExceptionQ(17, {}), ExceptionQ(17, _Integer), ExceptionQ(17, {\"io\", 3})}", //
        "{ExceptionQ(17,{}),ExceptionQ(17,_Integer),ExceptionQ(17,{io,3})}");
    check("{ExceptionQ(Failure(\"io\", <||>)), ExceptionQ(Exception({\"io\"}, <|\"ExceptionPayload\" -> 1|>))}", //
        "{False,True}");
    check("{ExceptionTypes(), ExceptionTypes(All), ExceptionTypes({\"io\", x}), "
        + "ExceptionTypeRegisteredQ(\"io\"), ExceptionTypeRegisteredQ(\"io\", x), "
        + "ExceptionTypeRegisteredQ(\"io\", 3)}", //
        "{{},{},{},False,False,ExceptionTypeRegisteredQ(io,3)}");
    // other arguments give a Failure without a message
    check("f = ExceptionTypes(17, \"io\"); {Head(f), f[[1]], f[[2]][\"ErrorType\"], "
        + "f[[2]][\"FailingPayload\"], f[[2]][\"ExceptionTagList\"]}", //
        "{Failure,ErrorHandlingError,InvalidFunctionArguments,{17,io},{ErrorHandlingException}}");
    check("ExceptionTypes(2/5)[\"Message\"]", //
        "Invalid arguments types. The first argument must be one of: All, a valid exception tag (string or symbol), or a list of valid tags, and the second optional argument must be a string, if present. The passed arguments were {2/5}.");
  }
}
