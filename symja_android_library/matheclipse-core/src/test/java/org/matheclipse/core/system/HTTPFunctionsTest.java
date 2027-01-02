package org.matheclipse.core.system;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * <code>HTTPRequest</code>, <code>HTTPResponse</code> and <code>URLRead</code>; the requests go to
 * a server on the loopback address, so that no test depends on the internet.
 */
@Isolated("switches the file access of the JVM on")
public class HTTPFunctionsTest extends ExprEvaluatorTestCase {

  private final boolean fileSystemEnabled = Config.FILESYSTEM_ENABLED;

  private HttpServer server;

  /** A Symja string literal of the server's address, left open for a path to be appended. */
  private String base;

  /** The method of the last request to <code>/record</code>. */
  private volatile String recordedMethod;

  /** Answers with the decoded Basic credentials it was sent, or <code>none</code>. */
  private static void credentials(HttpExchange exchange) throws IOException {
    String authorization = exchange.getRequestHeaders().getFirst("Authorization");
    String text = authorization == null ? "none"
        : new String(java.util.Base64.getDecoder().decode(authorization.substring(6)),
            StandardCharsets.UTF_8);
    respond(exchange, 200, "text/plain", text, StandardCharsets.UTF_8);
  }

  @BeforeEach
  public void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/hello", exchange -> {
      exchange.getResponseHeaders().set("X-Greeting", "yes");
      respond(exchange, 200, "text/plain; charset=utf-8", "Hello, Gauss", StandardCharsets.UTF_8);
    });
    // answers with what it was asked: method, content type, query and body
    server.createContext("/echo", exchange -> {
      String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String query = exchange.getRequestURI().getRawQuery();
      String type = exchange.getRequestHeaders().getFirst("Content-Type");
      String agent = exchange.getRequestHeaders().getFirst("User-Agent");
      respond(exchange, 200, "text/plain",
          exchange.getRequestMethod() + "|" + type + "|" + query + "|" + body + "|"
              + agent.startsWith("Symja"),
          StandardCharsets.UTF_8);
    });
    server.createContext("/latin1", exchange -> respond(exchange, 200,
        "text/plain; charset=ISO-8859-1", "Noether", StandardCharsets.ISO_8859_1));
    server.createContext("/missing",
        exchange -> respond(exchange, 404, "text/plain", "nothing here", StandardCharsets.UTF_8));
    server.createContext("/auth", HTTPFunctionsTest::credentials);
    server.createContext("/near", exchange -> {
      exchange.getResponseHeaders().set("Location", "/auth");
      exchange.sendResponseHeaders(302, -1);
      exchange.close();
    });
    server.createContext("/record", exchange -> {
      recordedMethod = exchange.getRequestMethod();
      respond(exchange, 200, "text/plain", "recorded", StandardCharsets.UTF_8);
    });
    server.createContext("/seeother", exchange -> {
      exchange.getResponseHeaders().set("Location", "/record");
      exchange.sendResponseHeaders(303, -1);
      exchange.close();
    });
    server.createContext("/moved", exchange -> {
      exchange.getResponseHeaders().set("Location", "/hello");
      exchange.sendResponseHeaders(302, -1);
      exchange.close();
    });
    server.start();
    base = "\"http://127.0.0.1:" + server.getAddress().getPort();
    Config.FILESYSTEM_ENABLED = true;
  }

  private static void respond(HttpExchange exchange, int status, String contentType, String body,
      Charset charset) throws IOException {
    byte[] bytes = body.getBytes(charset);
    exchange.getResponseHeaders().set("Content-Type", contentType);
    exchange.sendResponseHeaders(status, bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  @AfterEach
  public void stopServer() {
    server.stop(0);
    Config.FILESYSTEM_ENABLED = fileSystemEnabled;
    evaluator.getEvalEngine().setFileSandboxRoot(null);
  }

  @Test
  public void testHTTPRequestForms() {
    check("HTTPRequest(\"https://maths.example/a/b?x=1&y=two#top\")", //
        "HTTPRequest(https://maths.example/a/b?x=1&y=two#top,<||>)");
    check("HTTPRequest(URL(\"https://maths.example\"))", //
        "HTTPRequest(URL(https://maths.example),<||>)");
    check("HTTPRequest(\"https://maths.example\", <|\"Method\" -> \"POST\"|>)", //
        "HTTPRequest(https://maths.example,<|Method->POST|>)");
    check("HTTPRequest(<|\"Domain\" -> \"maths.example\"|>)", //
        "HTTPRequest(<|Domain->maths.example|>,<||>)");
    check("HTTPRequest(1, 2)", //
        "HTTPRequest(1,2)");
    check("HTTPRequest(URL(\"https://maths.example/q\"))[\"Path\"]", //
        "{,q}");
  }

  @Test
  public void testHTTPRequestURLParts() {
    check("r = HTTPRequest(\"https://maths.example/a/b%20c?x=1&y=two#top\");"
        + "{r(\"Scheme\"), r(\"Domain\"), r(\"Port\"), r(\"Path\"), r(\"PathString\"),"
        + " r(\"Query\"), r(\"QueryString\"), r(\"Fragment\"), r(\"Method\"), r(Method)}", //
        "{https,maths.example,None,{,a,b c},/a/b%20c,{x->1,y->two},x=1&y=two,top,GET,GET}");
    check("r = HTTPRequest(\"http://ada:secret@maths.example:8080/p\");"
        + "{r(\"User\"), r(\"Username\"), r(\"Password\"), r(\"Port\"), r(\"AbsoluteDomain\"),"
        + " r(\"AbsolutePath\"), r(\"URL\")}", //
        "{ada:secret,ada,secret,8080,http://ada:secret@maths.example:8080,"
            + "http://ada:secret@maths.example:8080/p,http://maths.example:8080/p}");
    // a URL without query or fragment
    check("r = HTTPRequest(\"https://maths.example\");"
        + "{r(\"Path\"), r(\"Query\"), r(\"QueryString\"), r(\"Fragment\"), r(\"Body\")}", //
        "{{},{},None,None,}");
    check("r = HTTPRequest(\"https://maths.example\");"
        + "{r(\"ContentType\"), r(\"Cookies\"), r(\"BodyBytes\"), r(\"FormRules\")}", //
        "{None,Automatic,{},{}}");
    // without a scheme the URL is an http URL
    check("r = HTTPRequest(\"maths.example/p\");"
        + "{r(\"Scheme\"), r(\"Domain\"), r(\"URL\")}", //
        "{http,maths.example,http://maths.example/p}");
  }

  @Test
  public void testHTTPRequestFromAssociation() {
    check("HTTPRequest(\"http://maths.example/s\", <|\"Query\" -> {\"q\" -> \"a b\", \"n\" -> 3}|>)"
        + "[\"URL\"]", //
        "http://maths.example/s?q=a+b&n=3");
    // the association's parts replace the URL's
    check("HTTPRequest(\"http://maths.example/s?old=1\", <|\"Query\" -> <|\"k\" -> \"v\"|>,"
        + " \"Port\" -> 81, \"Fragment\" -> \"f\"|>)[\"URL\"]", //
        "http://maths.example:81/s?k=v#f");
    check("HTTPRequest(<|\"Scheme\" -> \"https\", \"Domain\" -> \"maths.example\","
        + " \"Path\" -> {\"\", \"x\", \"y\"}|>)[\"URL\"]", //
        "https://maths.example/x/y");
    check("HTTPRequest(<|\"Scheme\" -> \"https\", \"Domain\" -> \"maths.example\","
        + " \"Path\" -> \"x/y\"|>)[\"URL\"]", //
        "https://maths.example/x/y");
    // "URL" is not a part of a request
    check("HTTPRequest(<|\"URL\" -> \"https://maths.example/z\", Method -> \"DELETE\"|>)"
        + "[{\"URL\", Method}]", //
        "<|URL->http://,Method->DELETE|>");
  }

  @Test
  public void testHTTPRequestBodyAndHeaders() {
    check("r = HTTPRequest(\"http://maths.example\", <|\"Method\" -> \"POST\", \"Body\" -> \"abc\"|>);"
        + "{r(\"ContentType\"), r(\"Body\"), r(\"BodyBytes\")}", //
        "{text/plain;charset=utf-8,abc,{97,98,99}}");
    check("r = HTTPRequest(\"http://maths.example\", <|\"Body\" -> {\"a\" -> \"1 2\", \"b\" -> 3}|>);"
        + "{r(\"ContentType\"), r(\"Body\"), r(\"FormRules\")}", //
        "{application/x-www-form-urlencoded,a=1+2&b=3,{a->1 2,b->3}}");
    check("r = HTTPRequest(\"http://maths.example\", <|\"Body\" -> ByteArray({1, 2, 255})|>);"
        + "{r(\"ContentType\"), r(\"BodyBytes\")}", //
        "{text/plain;charset=iso-8859-1,{1,2,255}}");
    check("r = HTTPRequest(\"http://maths.example\", <|\"Headers\" -> {\"User-Agent\" -> \"me\","
        + " \"Accept\" -> \"text/plain\"}, \"ContentType\" -> \"application/json\"|>);"
        + "{r(\"Headers\"), r(\"UserAgent\"), r(\"ContentType\")}", //
        "{{user-agent->me,accept->text/plain,content-type->application/json},me,application/json}");
    // without a user agent Symja's own is listed
    check("StringStartsQ(\"user-agent\" /. HTTPRequest(\"http://maths.example\")[\"Headers\"],"
        + " \"Symja\")", //
        "True");
  }

  @Test
  public void testHTTPRequestProperties() {
    check("HTTPRequest(\"http://maths.example\")[\"Properties\"]", //
        "{AbsoluteDomain,AbsolutePath,Body,BodyByteArray,BodyBytes,ContentType,Cookies,Domain,"
            + "FormRules,Fragment,Headers,Password,Path,PathString,Port,Query,QueryString,Scheme,"
            + "URL,User,UserAgent,Username,Method}");
    // HTTPRequest: Foo is not a known property ...
    check("HTTPRequest(\"http://maths.example\")[\"Foo\"]", //
        "HTTPRequest(http://maths.example,<||>)[Foo]");
    check("HTTPRequest(\"http://maths.example\")[{\"Scheme\", \"Foo\"}]", //
        "<|Scheme->http,Foo->$Failed|>");
    // not a valid object: the call stays
    check("HTTPRequest(1, 2)[\"Method\"]", //
        "HTTPRequest(1,2)[Method]");
  }

  @Test
  public void testHTTPResponseObject() {
    check("r = HTTPResponse(\"lost\", <|\"StatusCode\" -> 404,"
        + " \"Headers\" -> {\"Content-Type\" -> \"text/plain\"}|>);"
        + "{r(\"StatusCode\"), r(\"StatusCodeDescription\"), r(\"Body\"), r(\"BodyBytes\"),"
        + " r(\"ContentType\"), r(\"Headers\"), r(\"CharacterEncoding\")}", //
        "{404,Not Found,lost,{108,111,115,116},text/plain,{content-type->text/plain},utf-8}");
    check("HTTPResponse(\"fine\")[{\"StatusCode\", \"StatusCodeDescription\", \"Cookies\"}]", //
        "<|StatusCode->200,StatusCodeDescription->OK,Cookies->{}|>");
    check("HTTPResponse(\"fine\")[\"Properties\"]", //
        "{Body,BodyByteArray,BodyBytes,CharacterEncoding,ContentType,Headers,StatusCode,"
            + "StatusCodeDescription,Version}");
    // a string body becomes the bytes of the string
    check("r = HTTPResponse(\"fine\"); {Head(r[[1]]), Normal(r[[1]]), Rest(List @@ r)}", //
        "{ByteArray,{102,105,110,101},{<||>,CharacterEncoding->UTF-8}}");
    // HTTPResponse: Foo is not a known property ...
    check("HTTPResponse(\"fine\")[\"Foo\"]", //
        "HTTPResponse(ByteArray[4 Bytes],<||>,CharacterEncoding->UTF-8)[Foo]");
    check("HTTPResponse(ByteArray({78, 111, 101}), <|\"StatusCode\" -> 201|>)[\"Body\"]", //
        "Noe");
  }

  @Test
  public void testURLRead() {
    check("r = URLRead(" + base + "/hello\");"
        + "{Head(r), r(\"StatusCode\"), r(\"Body\"), r(\"ContentType\"),"
        + " r(\"CharacterEncoding\"), \"x-greeting\" /. r(\"Headers\"), Keys(r[[2]]), r[[3]]}", //
        "{HTTPResponse,200,Hello, Gauss,text/plain; charset=utf-8,utf-8,yes,"
            + "{Headers,StatusCode,Cookies},CharacterEncoding->Automatic}");
    check("URLRead(" + base + "/hello\", \"Body\")", //
        "Hello, Gauss");
    check("URLRead(URL(" + base + "/hello\"), {\"StatusCode\", \"Body\"})", //
        "<|StatusCode->200,Body->Hello, Gauss|>");
    // decoded in the charset the server named
    check("URLRead(" + base + "/latin1\", \"Body\")", //
        "Noether");
    // a redirect is followed
    check("URLRead(" + base + "/moved\", \"Body\")", //
        "Hello, Gauss");
    // an error status is an answer too
    check("URLRead(" + base + "/missing\", {\"StatusCode\", \"Body\"})", //
        "<|StatusCode->404,Body->nothing here|>");
    check("URLRead({" + base + "/hello\", " + base + "/missing\"}, \"StatusCode\")", //
        "{200,404}");
  }

  @Test
  public void testURLReadCredentials() throws IOException {
    // user info in a URL is percent-encoded, but a + in it is a plus sign
    check("URLRead(\"http://ada:x%2By+z@127.0.0.1:" + server.getAddress().getPort()
        + "/auth\", \"Body\")", //
        "ada:x+y+z");
    // a percent which introduces no escape leaves the user info as written
    check("URLRead(\"http://ada:a+b%zz@127.0.0.1:" + server.getAddress().getPort()
        + "/auth\", \"Body\")", //
        "ada:a+b%zz");
    // a password given in the association is sent as it is
    check("URLRead(HTTPRequest(" + base + "/auth\", <|\"Username\" -> \"ada\","
        + " \"Password\" -> \"a+b%41\"|>), \"Body\")", //
        "ada:a+b%41");
    // a redirect on the same server keeps the credentials
    check("URLRead(HTTPRequest(" + base + "/near\", <|\"Username\" -> \"ada\","
        + " \"Password\" -> \"pw\"|>), \"Body\")", //
        "ada:pw");
    // a redirect to another server drops them
    HttpServer other =
        HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    other.createContext("/auth", HTTPFunctionsTest::credentials);
    other.start();
    try {
      server.createContext("/away", exchange -> {
        exchange.getResponseHeaders().set("Location",
            "http://127.0.0.1:" + other.getAddress().getPort() + "/auth");
        exchange.sendResponseHeaders(302, -1);
        exchange.close();
      });
      check("URLRead(HTTPRequest(" + base + "/away\", <|\"Username\" -> \"ada\","
          + " \"Password\" -> \"pw\"|>), \"Body\")", //
          "none");
    } finally {
      other.stop(0);
    }
  }

  @Test
  public void testAbsolutePathEscapesCredentials() {
    // user info from the association is escaped in a URL, user info from a URL is kept
    check("r = HTTPRequest(\"http://maths.example/p\", <|\"Username\" -> \"ada\","
        + " \"Password\" -> \"p@ss:1 2\"|>); {r(\"AbsolutePath\"), r(\"AbsoluteDomain\"), r(\"Password\")}", //
        "{http://ada:p%40ss%3A1%202@maths.example/p,http://ada:p%40ss%3A1%202@maths.example,p@ss:1 2}");
    check("HTTPRequest(\"http://ada:x%2By@maths.example/p\")[\"AbsolutePath\"]", //
        "http://ada:x%2By@maths.example/p");
  }

  @Test
  public void testURLReadHeadAfterSeeOther() {
    // a 303 turns other methods into GET, but a HEAD stays a HEAD
    check("URLRead(HTTPRequest(" + base + "/seeother\", <|\"Method\" -> \"HEAD\"|>), "
        + "\"StatusCode\")", //
        "200");
    org.junit.jupiter.api.Assertions.assertEquals("HEAD", recordedMethod);
    check("URLRead(HTTPRequest(" + base + "/seeother\", <|\"Method\" -> \"POST\","
        + " \"Body\" -> \"z\"|>), \"Body\")", //
        "recorded");
    org.junit.jupiter.api.Assertions.assertEquals("GET", recordedMethod);
  }

  @Test
  public void testURLReadGetWithBody() {
    // a GET request goes without its body; sending it would turn the request into a POST
    check("URLRead(HTTPRequest(" + base + "/record\", <|\"Body\" -> \"amount=100\"|>), "
        + "\"Body\")", //
        "recorded");
    org.junit.jupiter.api.Assertions.assertEquals("GET", recordedMethod);
    check("URLRead(HTTPRequest(" + base + "/record\", <|\"Method\" -> \"HEAD\", "
        + "\"Body\" -> \"x\"|>), \"StatusCode\")", //
        "200");
    org.junit.jupiter.api.Assertions.assertEquals("HEAD", recordedMethod);
  }

  @Test
  public void testURLReadSendsTheRequest() {
    check("URLRead(" + base + "/echo?x=1\", \"Body\")", //
        "GET|null|x=1||true");
    check("URLRead(HTTPRequest(" + base + "/echo\", <|\"Method\" -> \"POST\","
        + " \"Body\" -> \"z=3\", \"Query\" -> {\"n\" -> 2}|>), \"Body\")", //
        "POST|text/plain;charset=utf-8|n=2|z=3|true");
    check("URLRead(HTTPRequest(" + base + "/echo\", <|\"Method\" -> \"PUT\","
        + " \"Body\" -> {\"a\" -> \"b c\"}|>), \"Body\")", //
        "PUT|application/x-www-form-urlencoded|null|a=b+c|true");
  }

  @Test
  public void testURLReadFailures() {
    check("URLRead(42)", //
        "URLRead(42)");
    // URLRead: Only http and https addresses can be read.
    check("f = URLRead(\"ftp://127.0.0.1/\");"
        + "Keys(f[[2]])", //
        "{MessageTemplate,MessageParameters,URL,HTTPRequest,Counter}");
    check("f = URLRead(\"ftp://127.0.0.1/\");"
        + "{f[[1]], List @@ f(\"MessageTemplate\"), f(\"Counter\")}", //
        "{ConnectionFailure,{URLRead,iurl},1}");
    check("f = URLRead(\"ftp://127.0.0.1/\"); {f(\"MessageParameters\"), f(\"HTTPRequest\")}", //
        "{{ftp://127.0.0.1/},HTTPRequest(ftp://127.0.0.1/,<||>)}");
    check("URLRead(\"ftp://127.0.0.1/\")[\"Message\"]", //
        "Could not connect to ftp://127.0.0.1/.");
    // not a URL: no message
    check("f = URLRead(\"no scheme at all\"); {f(\"URL\"), f(\"HTTPRequest\")}", //
        "{http://no scheme at all,HTTPRequest(no scheme at all,<||>)}");
  }

  @Test
  public void testInertHeads() {
    check("{IPAddress(\"192.168.0.1\"), IPAddress(\"::1\"), IPAddress(1)}", //
        "{IPAddress(192.168.0.1),IPAddress(::1),IPAddress(1)}");
    check("ExternalIdentifier(\"WikidataID\", \"Q42\")", //
        "ExternalIdentifier(WikidataID,Q42)");
    check("{DatedUnit(\"USDollars\", 1990), DatedUnit(\"USDollars\", {1990}),"
        + " DatedUnit(\"USDollars\")}", //
        "{DatedUnit(USDollars,1990),DatedUnit(USDollars,{1990}),USDollars}");
    check("Quantity(5, DatedUnit(\"USDollars\", {1990}))", //
        "Quantity(5,DatedUnit(USDollars,{1990}))");
    check("HTTPResponse(ByteArray({71, 97, 117, 115, 115}))[\"Body\"]", //
        "Gauss");
    check("Quantity(5, DatedUnit(\"USDollars\", {1990})) // InputForm", //
        "Quantity(5,DatedUnit(\"USDollars\",{1990}))");
  }

  @Test
  public void testSandboxSendsOnlyToThePublicInternet(@TempDir Path root) {
    evaluator.getEvalEngine().setFileSandboxRoot(root);
    // URLRead: This address is not on the public internet.
    check("URLRead(" + base + "/hello\")[\"Tag\"]", //
        "ConnectionFailure");
    // URLRead: Only GET and HEAD requests can be sent here.
    check("URLRead(HTTPRequest(\"https://maths.example\", <|\"Method\" -> \"POST\"|>))[\"Tag\"]", //
        "ConnectionFailure");
  }
}
