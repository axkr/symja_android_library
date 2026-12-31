package org.matheclipse.discord;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.commons.io.output.StringBuilderWriter;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalControlledCallable;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.ExprEvaluator;
import org.matheclipse.core.eval.exception.AbortException;
import org.matheclipse.core.eval.exception.FailedException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.form.Documentation;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.numbertheory.Primality;
import org.matheclipse.image.expression.data.ImageExpr;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.parser.client.Scanner;
import org.matheclipse.parser.client.SyntaxError;
import org.matheclipse.parser.client.math.MathException;
import discord4j.common.ReactorResources;
import discord4j.common.close.CloseException;
import discord4j.core.DiscordClient;
import discord4j.core.GatewayDiscordClient;
import discord4j.core.event.domain.lifecycle.ReadyEvent;
import discord4j.core.event.domain.message.MessageCreateEvent;
import discord4j.core.object.entity.Message;
import discord4j.core.object.entity.User;
import discord4j.core.object.entity.channel.MessageChannel;
import discord4j.core.spec.EmbedCreateSpec;
import discord4j.core.spec.MessageCreateSpec;
import discord4j.gateway.GatewayReactorResources;
import discord4j.gateway.intent.Intent;
import discord4j.gateway.intent.IntentSet;
import io.netty.resolver.DefaultAddressResolverGroup;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

public class SymjaBot {
  private static final DateTimeFormatter TIME_FORMATTER =
      DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss");

  /**
   * Time out in seconds, if no result could be created by the Symja interpreter.
   */
  private static int TIMEOUT_SECONDS = 30;

  /** The environment variable with the bot token, read if there is no program argument. */
  private static final String TOKEN_VARIABLE = "SYMJA_DISCORD_TOKEN";

  /**
   * The events this bot receives. Without {@link Intent#MESSAGE_CONTENT} Discord delivers the
   * messages of a server with an empty text. That intent is privileged: it isn't part of the default
   * intents of Discord4J and must also be enabled for the bot in the Discord developer portal.
   */
  static final IntentSet INTENTS = IntentSet.of(Intent.GUILDS, Intent.GUILD_MESSAGES,
      Intent.DIRECT_MESSAGES, Intent.MESSAGE_CONTENT);

  /** Gateway close code: a privileged intent isn't enabled in the Discord developer portal. */
  private static final int DISALLOWED_INTENTS = 4014;

  public static void main(String[] args) {
    String theDiscordToken = args.length > 0 ? args[0] : System.getenv(TOKEN_VARIABLE);
    if (theDiscordToken != null && !theDiscordToken.isBlank()) {
      Locale.setDefault(Locale.US);
      ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
      // Compile / CompiledFunction / CompilePrint are not available here: the
      // matheclipse-compile module is deliberately not on this module's classpath, so the
      // symbols stay unevaluated. See COMPILE_MODULE_PLAN.md section 6.2.
      Config.JAVA_UNSAFE = true;
      Config.SHORTEN_STRING_LENGTH = 512;
      Config.FILESYSTEM_ENABLED = false;
      Config.FUZZY_PARSER = true;
      Config.UNPROTECT_ALLOWED = false;
      Config.JAS_NO_THREADS = true;
      Config.MATHML_TRIG_LOWERCASE = false;
      Config.MAX_AST_SIZE = 20000;
      Config.MAX_OUTPUT_SIZE = 10000;
      Config.MAX_BIT_LENGTH = 200000;
      Config.MAX_POLYNOMIAL_DEGREE = 100;
      Config.MAX_INPUT_LEAVES = 100L;
      Config.MAX_MATRIX_DIMENSION_SIZE = 100;
      Config.PRIME_FACTORS = new Primality();
      EvalEngine.get().setPackageMode(true);
      F.initSymja();
      // last: creating the built-in symbols needs an engine which isn't locked
      Config.SHARED_JVM = true;
      System.out.println("Symja Version: " + Config.VERSION + " initialized");
      GatewayDiscordClient client;
      try {
        client = connect(DiscordClient.builder(theDiscordToken) //
            .setReactorResources(ReactorResources.builder() //
                .httpClient(withJavaResolver(ReactorResources.DEFAULT_HTTP_CLIENT.get())).build())
            .build());
      } catch (CloseException cex) {
        if (cex.getCode() == DISALLOWED_INTENTS) {
          System.out.println("Discord refused the login: enable the \"Message Content Intent\" of the"
              + " bot at https://discord.com/developers/applications");
          return;
        }
        throw cex;
      }
      if (client != null) {
        client.getEventDispatcher().on(ReadyEvent.class).subscribe(event -> {
          LocalDateTime now = LocalDateTime.now();
          final User self = event.getSelf();
          System.out.println(String.format(TIME_FORMATTER.format(now) + ": Logged in as %s",
              self.getUsername()));
        });
        listen(client);
        client.onDisconnect().block();
      } else {
        System.out.println("DiscordClientBuilder...block() returns null.");
      }
    } else {
      System.out.println("The discord bot token has to be set in the environment variable "
          + TOKEN_VARIABLE + " or as the first argument.");
    }
  }

  /**
   * Log in with the {@link #INTENTS} this bot needs.
   */
  static GatewayDiscordClient connect(DiscordClient discordClient) {
    return discordClient.gateway() //
        .setEnabledIntents(INTENTS) //
        .setGatewayReactorResources(resources -> GatewayReactorResources.builder(resources)
            .httpClient(withJavaResolver(
                ReactorResources.newHttpClient(ConnectionProvider.create("symja-gateway"))))
            .build()) //
        .login() //
        .block();
  }

  /**
   * Look up host names with the resolver of the JDK. The default one of Netty needs a native library
   * on macOS, which isn't on the class path for every processor, to read the DNS settings.
   */
  private static HttpClient withJavaResolver(HttpClient httpClient) {
    return httpClient.resolver(DefaultAddressResolverGroup.INSTANCE);
  }

  /**
   * Answer the messages which start with one of the prefixes of this bot.
   */
  static void listen(GatewayDiscordClient client) {
    client.on(MessageCreateEvent.class).subscribe(event -> {
      final Message message = event.getMessage();
      Optional<User> author = message.getAuthor();
      if (author.isPresent() && !author.get().isBot() && filterMessage(message)) {
        try {
          createMessage(message);
        } catch (RuntimeException rex) {
          // an exception which leaves this method cancels the subscription, and the bot would not
          // answer any further message
          rex.printStackTrace();
        }
      }
    });
  }

  private static void createMessage(final Message message) {
    String content = message.getContent().trim();
    if (content.length() > 3) {
      String start = content.substring(0, 3);
      content = content.substring(3).trim();
      String postfix = Scanner.balanceCode(content);
      if (postfix != null && postfix.length() > 0) {
        // there are open brackets which needs to be balanced
        content = content + postfix;
      }
      // if (start.equals("!@@")) {
      // IExpr result = parseExpr(content);
      // double[] v = result.toDoubleVector();
      // if (v != null) {
      // String str = ASCIIGraph.fromSeries(v).plot();
      // final MessageChannel channel = message.getChannel().block();
      // channel.createMessage("```\n" + str + "\n```").block();
      // }
      // } else
      Mono<MessageChannel> mChannel = message.getChannel();
      if (start.equals("!~~")) {
        reply(interpreter("N(" + content + ")", TIMEOUT_SECONDS), mChannel);
      } else if (start.equals("!>>")) {
        reply(interpreter(content, TIMEOUT_SECONDS), mChannel);
      }
    }
  }

  private static void reply(Object result, Mono<MessageChannel> mChannel) {
    if (result instanceof ImageExpr) {
      sendBufferedImage((ImageExpr) result, mChannel);
      return;
    }
    MessageCreateSpec spec = textMessage(result.toString());
    mChannel.flatMap(channel -> channel.createMessage(spec)).block();
  }

  /**
   * Create a message Discord accepts: it rejects an empty message and one which is longer than
   * {@link Message#MAX_CONTENT_LENGTH}. A longer text is sent as an attached file.
   */
  static MessageCreateSpec textMessage(String text) {
    String content = text.trim();
    if (content.isEmpty()) {
      content = "No result";
    }
    if (content.length() <= Message.MAX_CONTENT_LENGTH) {
      return MessageCreateSpec.builder().content(content).build();
    }
    return MessageCreateSpec.builder() //
        .addFile("result.md", null,
            new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8))) //
        .build();
  }

  static String inlineInterpreter(String content) {
    StringBuilder buf = new StringBuilder(content.length() + 100);
    int lastIndex = 0;
    int beginIndex = 0;
    int offset = 7;
    while (true) {
      offset = 7;
      beginIndex = content.indexOf("\n```mma", beginIndex);
      if (beginIndex < 0) {
        offset = 9;
        beginIndex = content.indexOf("\n```symja");
      }
      if (beginIndex > 0) {
        int endIndex = content.indexOf("\n```", beginIndex + offset);
        if (endIndex > beginIndex) {
          buf.append(content.substring(lastIndex, beginIndex));
          lastIndex = endIndex + 4;

          String subSource = content.substring(beginIndex + offset + 1, endIndex);
          String postfix = Scanner.balanceCode(subSource);
          if (postfix != null && postfix.length() > 0) {
            // there are open brackets which needs to be balanced
            subSource = subSource + postfix;
          }
          Object result = interpreter(subSource, 30);
          buf.append("\n" + result.toString().trim() + "\n");

          System.out.println(subSource);
          beginIndex++;
          continue;
        }
      }
      buf.append(content.substring(lastIndex));
      break;
    }
    return buf.toString();
  }

  /**
   * Turn a graphic into the bitmap this channel can carry.
   *
   * <p>
   * Every plot evaluates to {@code Graphics} or {@code Graphics3D}, which is an SVG document rather
   * than something that can be posted here, so it is drawn once into an image. This used to be
   * done by giving three of the plots a different evaluator that returned a bitmap directly; going
   * through the rendering instead covers all of them, and shows the same picture the console and
   * the web front end show.
   *
   * @return <code>null</code> if the result is not a graphic
   */
  private static IExpr rasterize(IExpr result) {
    if (result instanceof IAST
        && (result.isGraphicsObject() || result.isAST(S.Graphics3D))) {
      ImageExpr picture = ImageExpr.toImageExpr((IAST) result);
      return picture == null ? null : onWhite(picture.getBufferedImage());
    }
    return null;
  }

  /**
   * Draw a picture on a white background. A graphic without a <code>Background</code> is transparent,
   * and its black axes and labels can't be read on the dark theme of Discord.
   */
  private static ImageExpr onWhite(BufferedImage picture) {
    BufferedImage opaque =
        new BufferedImage(picture.getWidth(), picture.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = opaque.createGraphics();
    graphics.drawImage(picture, 0, 0, Color.WHITE, null);
    graphics.dispose();
    return new ImageExpr(opaque, null);
  }

  private static void sendBufferedImage(ImageExpr imageExpr, Mono<MessageChannel> mChannel) {
    BufferedImage bufferedImage = imageExpr.getBufferedImage();
    try (ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
      ImageIO.write(bufferedImage, "png", outputStream);
      InputStream inputStream = new ByteArrayInputStream(outputStream.toByteArray());
      EmbedCreateSpec embed = EmbedCreateSpec.builder().image("attachment://file-name.png").build();
      mChannel //
          .flatMap(ch -> ch.createMessage(MessageCreateSpec.builder() //
              .addFile("file-name.png","PNG image", inputStream).addEmbed(embed).build()))
          .block();
    } catch (IOException e) {
      e.printStackTrace();
    }
  }

  private static boolean filterMessage(Message message) {
    String content = message.getContent().trim();
    if (content.length() > 3) {
      String start = content.substring(0, 3);
      if (start.equals("!>>") || start.equals("!~~") || start.equals("!@@")) {
        return true;
      }
    }
    return false;
  }

  public static Object interpreter(final String trimmedInput, int seconds) {
    ExprEvaluator evaluator = new ExprEvaluator(false, (short) 100);
    IExpr result;
    final StringBuilderWriter buf = new StringBuilderWriter();
    try {
      if (trimmedInput.length() > 1 && trimmedInput.charAt(0) == '?') {
        StringBuilder docBuf = new StringBuilder();
        Documentation.getMarkdown(docBuf, trimmedInput.substring(1));
        String docString = docBuf.toString();
        if (docString.length() > 0) {
          int indx = docString.indexOf("### Github");
          if (indx > 0) {
            docString = docString.substring(0, indx);
          }
          return docString;
        }
        Documentation.usageDocumentation(docBuf, trimmedInput.substring(1));
        docString = docBuf.toString();
        if (docString.length() > 0) {
          int indx = docString.indexOf("### Github");
          if (indx > 0) {
            docString = docString.substring(0, indx);
          }
          return docString;
        }
        return "No help page found";
      }
      System.out.println(trimmedInput);

      result = evaluator.evaluateWithTimeout(trimmedInput, seconds, TimeUnit.SECONDS, true,
          new EvalControlledCallable(evaluator.getEvalEngine()));
      if (result instanceof ImageExpr) {
        return result;
      }
      IExpr picture = rasterize(result);
      if (picture != null) {
        return picture;
      }
      if (result != null) {
        return printResultShortened(trimmedInput, result);
      }
    } catch (final AbortException re) {
      // try {
      return printResultShortened(trimmedInput, S.$Aborted);
      // } catch (IOException e) {
      // Validate.printException(buf, e);
      // stderr.println(buf.toString());
      // stderr.flush();
      // return "";
      // }
    } catch (final FailedException re) {
      // try {
      return printResultShortened(trimmedInput, S.$Failed);
      // } catch (IOException e) {
      // Validate.printException(buf, e);
      // stderr.println(buf.toString());
      // stderr.flush();
      // return "";
      // }
    } catch (final SyntaxError se) {
      String msg = se.getMessage();
      // stderr.println(msg);
      // stderr.flush();
      return "\n```mma\n" + msg + "\n```\n";
    } catch (final RuntimeException re) {
      Throwable me = re.getCause();
      if (me instanceof MathException) {
        Validate.printException(buf, me);
      } else {
        Validate.printException(buf, re);
      }
      // stderr.println(buf.toString());
      // stderr.flush();
      return "";
    } catch (final Exception e) {
      Validate.printException(buf, e);
      // stderr.println(buf.toString());
      // stderr.flush();
      return "";
    } catch (final OutOfMemoryError e) {
      Validate.printException(buf, e);
      // stderr.println(buf.toString());
      // stderr.flush();
      return "";
    } catch (final StackOverflowError e) {
      Validate.printException(buf, e);
      // stderr.println(buf.toString());
      // stderr.flush();
      return "";
    }
    return buf.toString();
  }

  private static String printResultShortened(String strInput, IExpr result) {
    StringBuilder buf = new StringBuilder("\nInput:\n```mma\n" + strInput + "\n```");

    String output;
    if (result.isASTSizeGE(S.JSFormData, 2)) {
      output = Errors.shorten(result.first());
      buf.append("\n```javascript\n" + output + "\n```\n");
      return buf.toString();
    }
    if (result.isPresent()) {
      output = Errors.shorten(result);
    } else {
      output = "Null";
    }
    if (result.isString()) {
      IStringX str = (IStringX) result;
      int mimeType = str.getMimeType();

      String strTemp = str.toString();
      if (strTemp.length() < 8196) {
        output = strTemp;
      }
      switch (mimeType) {
        case IStringX.APPLICATION_JAVA:
          buf.append("\nOutput:\n```java\n" + output + "\n```\n");
          return buf.toString();
        case IStringX.APPLICATION_JAVASCRIPT:
          buf.append("\nOutput:\n```javascript\n" + output + "\n```\n");
          return buf.toString();
        case IStringX.APPLICATION_SYMJA:
          buf.append("\nOutput:\n```\n" + output + "\n```\n");
          return buf.toString();
        case IStringX.TEXT_LATEX:
          buf.append("\nOutput:\n```LaTeX\n" + output + "\n```\n");
          return buf.toString();
        case IStringX.TEXT_MATHML:
          buf.append("\nOutput:\n```xml\n" + output + "\n```\n");
          return buf.toString();
        case IStringX.TEXT_JSON:
          buf.append("\nOutput:\n```json\n" + output + "\n```\n");
          return buf.toString();
      }
      buf.append(output);
      return buf.toString();
    }
    buf.append("\nOutput:\n```mma\n" + output + "\n```\n");
    return buf.toString();
  }

}
